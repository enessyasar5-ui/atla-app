package com.startup.social.it;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Date;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Kimlik doğrulama, oturum ve genel HTTP güvenliği (OWASP A01/A02/A05/A07). */
class AuthenticationSecurityIT extends ApiIT {

    private static final String SERVER_SECRET = "integration-tests-only-secret-0123456789-abcdefghijklmnopqrstuvwxyz";

    @ParameterizedTest(name = "girişsiz {0} → 401")
    @ValueSource(strings = {
            "/api/me", "/api/routes/requests", "/api/reservations", "/api/privacy", "/api/privacy/export",
            "/api/ratings/pending", "/api/safety/emergency-contact", "/api/referrals/me", "/api/push/public-key",
            "/api/events", "/api/stops", "/api/admin/reports", "/api/admin/stop-hazards", "/api/admin/companies/1/members", "/api/notices", "/api/admin/decisions", "/api/blocks", "/api/admin/stop-objections"})
    void protectedEndpointsRequireLogin(String path) {
        Response response = get(path, null);
        assertEquals(401, response.status(), path + " → " + response.raw());
        assertEquals("UNAUTHORIZED", response.code());
    }

    @Test
    void forgedTokensAreRejected() {
        // Kontrol: aynı yöntemle, doğru anahtarla imzalanan token girer. Yoksa aşağıdakiler yanlış nedenle reddediliyor olabilir.
        assertEquals(200, withRawToken("GET", "/api/me", signed(SERVER_SECRET, DEMO)).status());

        // Başka anahtarla imzalanmış, admin e-postası taşıyan token
        String foreign = signed("attacker-secret-0123456789-abcdefghijklmnopqrstuvwxyz", DEMO);
        assertEquals(401, withRawToken("GET", "/api/me", foreign).status());

        // Eski, herkesin bildiği varsayılan anahtarla imzalanmış token
        String withOldDefault = signed("change-me-please-change-me-please-1234567890", DEMO);
        assertEquals(401, withRawToken("GET", "/api/me", withOldDefault).status());

        // "alg: none" — imzasız token hilesi
        String header = b64("{\"alg\":\"none\",\"typ\":\"JWT\"}");
        String payload = b64("{\"sub\":\"" + DEMO + "\",\"exp\":" + (System.currentTimeMillis() / 1000 + 3600) + "}");
        assertEquals(401, withRawToken("GET", "/api/me", header + "." + payload + ".").status());

        // Gerçek token'ın gövdesini değiştirip başka kullanıcıya çevirme
        String real = token(PASSENGER_BORNOVA);
        String[] parts = real.split("\\.");
        String tampered = parts[0] + "." + b64("{\"sub\":\"" + DEMO + "\",\"exp\":" + (System.currentTimeMillis() / 1000 + 3600) + "}") + "." + parts[2];
        assertEquals(401, withRawToken("GET", "/api/me", tampered).status());

        assertEquals(401, withRawToken("GET", "/api/me", "not-a-jwt").status());
    }

    @Test
    void validTokenOfDeletedOrUnknownUserIsRejected() {
        String unknown = signed(SERVER_SECRET, "nobody-" + System.nanoTime() + "@example.com");
        assertEquals(401, withRawToken("GET", "/api/me", unknown).status());
    }

    @Test
    void publicEndpointsStayPublicAndNarrow() {
        assertEquals(200, get("/api/features", null).status());
        assertEquals(404, get("/api/public/trip-share/" + "x".repeat(32), null).status());
        assertEquals(204, post("/api/client-errors", null, Map.of("message", "boom\nsahte log satiri", "source", "it")).status());
    }

    @Test
    void registrationRequiresConsentAndCannotEscalateRole() {
        Response withoutTerms = post("/api/auth/register", null, Map.of(
                "fullName", "Izinsiz", "phone", "05550001133", "email", "noterms-" + System.nanoTime() + "@example.com",
                "password", "Test-Password-123"));
        assertEquals(400, withoutTerms.status());
        assertEquals("TERMS_REQUIRED", withoutTerms.code());

        String email = "escalate-" + System.nanoTime() + "@example.com";
        Response escalate = post("/api/auth/register", null, Map.of(
                "fullName", "Rol Denemesi", "phone", "05550001144", "email", email, "password", "Test-Password-123",
                "acceptTerms", true, "role", "ADMIN", "activeContext", "COMPANY"));
        assertTrue(escalate.status() == 200 || escalate.status() == 201, escalate.raw());
        String token = loginToken(email, "Test-Password-123");
        assertEquals(403, withRawToken("GET", "/api/admin/reports", token).status(), "kayıtta gönderilen role=ADMIN yok sayılmalı");
    }

    @Test
    void profileNeverExposesPasswordHash() {
        Response me = get("/api/me", DEMO);
        assertEquals(200, me.status());
        assertFalse(me.raw().toLowerCase().contains("password"), "profil yanıtında parola alanı olmamalı");
        assertFalse(me.raw().contains("$2a$"), "bcrypt özeti sızmamalı");
    }

    @Test
    void bruteForceOnOneAccountIsThrottled() {
        String email = registerFreshUser();
        int lastStatus = 0;
        for (int attempt = 0; attempt < 12; attempt++) {
            lastStatus = send("POST", "/api/auth/login", null, Map.of("email", email, "password", "wrong-" + attempt), Map.of()).status();
        }
        assertEquals(429, lastStatus, "10 hatalı denemeden sonra giriş geçici olarak kilitlenmeli");
        Response correctButLocked = send("POST", "/api/auth/login", null, Map.of("email", email, "password", "Test-Password-123"), Map.of());
        assertEquals(429, correctButLocked.status(), "kilitliyken doğru parola da beklemeli");
    }

    @Test
    void wrongPasswordAndUnknownEmailLookTheSame() {
        Response wrongPassword = send("POST", "/api/auth/login", null, Map.of("email", DRIVER, "password", "yanlis-parola"), Map.of());
        Response unknownEmail = send("POST", "/api/auth/login", null, Map.of("email", "yok-" + System.nanoTime() + "@example.com", "password", "x"), Map.of());
        assertEquals(wrongPassword.status(), unknownEmail.status(), "hesap var mı yok mu anlaşılmamalı");
        assertEquals(wrongPassword.code(), unknownEmail.code());
    }

    @Test
    void errorsDoNotLeakInternals() {
        Response malformed = send("POST", "/api/ratings", token(DEMO), "{bozuk json", Map.of());
        assertEquals(400, malformed.status());
        assertFalse(malformed.raw().contains("Exception"), malformed.raw());
        assertFalse(malformed.raw().contains("at com."), "yığın izi (stack trace) sızmamalı");

        Response notFound = get("/api/reservations/987654321", DEMO);
        assertNotEquals(500, notFound.status());
        assertFalse(notFound.raw().contains("at com."));
    }

    @Test
    void apiResponsesCarrySecurityHeaders() {
        Response response = get("/api/me", DEMO);
        assertEquals("nosniff", response.headers().firstValue("X-Content-Type-Options").orElse(null));
        assertEquals("DENY", response.headers().firstValue("X-Frame-Options").orElse(null));
        assertTrue(response.headers().firstValue("Content-Security-Policy").orElse("").contains("default-src 'none'"));
        assertTrue(response.headers().firstValue("Cache-Control").orElse("").contains("no-store"), "kişisel yanıtlar önbelleğe alınmamalı");
    }

    @Test
    void corsOnlyAllowsKnownOrigins() {
        Response evil = send("OPTIONS", "/api/me", null, null, Map.of(
                "Origin", "https://evil.example", "Access-Control-Request-Method", "GET"));
        assertTrue(evil.headers().firstValue("Access-Control-Allow-Origin").isEmpty(), "yabancı siteye CORS izni verilmemeli");

        Response app = send("OPTIONS", "/api/me", null, null, Map.of(
                "Origin", "http://localhost:5173", "Access-Control-Request-Method", "GET"));
        assertEquals("http://localhost:5173", app.headers().firstValue("Access-Control-Allow-Origin").orElse(null));
    }

    /** Sunucunun kullandığı kütüphane kodundan bağımsız, elle imzalanmış token. */
    private static String signed(String secret, String email) {
        int length = secret.getBytes(StandardCharsets.UTF_8).length;
        JWSAlgorithm algorithm = length >= 64 ? JWSAlgorithm.HS512 : length >= 48 ? JWSAlgorithm.HS384 : JWSAlgorithm.HS256;
        SignedJWT jwt = new SignedJWT(new JWSHeader(algorithm), new JWTClaimsSet.Builder().subject(email).issueTime(new Date())
                .expirationTime(new Date(System.currentTimeMillis() + 3_600_000)).build());
        try {
            jwt.sign(new MACSigner(secret));
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
        return jwt.serialize();
    }

    private static String b64(String json) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(json.getBytes(StandardCharsets.UTF_8));
    }
}
