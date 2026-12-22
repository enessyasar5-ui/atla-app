package com.startup.social.it;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.TestPropertySource;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Entegrasyon testlerinin ortak tabanı: gerçek uygulama gerçek bir portta açılır, istekler gerçek HTTP ile
 * atılır (güvenlik filtreleri, CORS, başlıklar dahil). Tüm *IT sınıfları aynı ayarı kullandığı için uygulama
 * yalnızca bir kez açılır. Demo kullanıcıların parolası: 123456 (yalnızca test veritabanında).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(locations = "classpath:it.properties")
@Import(ApiIT.FreshDatabase.class)
public abstract class ApiIT {

    /** Testlerin saati: her zaman öğlen; geceyi sınayan test değiştirir ve geri alır. */
    protected static final AtomicReference<LocalTime> TIME_OF_DAY = new AtomicReference<>(LocalTime.NOON);

    /** Test veritabanını boşaltır ve gerçek migration dosyalarıyla kurar; adı _it ile bitmeyen veritabanına dokunmaz. */
    @TestConfiguration
    static class FreshDatabase {
        @Bean
        @Primary
        Clock testClock() {
            ZoneId zone = ZoneId.of("Europe/Istanbul");
            return new Clock() {
                @Override
                public ZoneId getZone() {
                    return zone;
                }

                @Override
                public Clock withZone(ZoneId other) {
                    throw new UnsupportedOperationException();
                }

                @Override
                public Instant instant() {
                    return LocalDate.now(zone).atTime(TIME_OF_DAY.get()).atZone(zone).toInstant();
                }
            };
        }

        @Bean
        FlywayMigrationStrategy cleanThenMigrate(@Value("${spring.datasource.url}") String url) {
            return flyway -> {
                if (!url.replaceAll("\\?.*", "").endsWith("_it")) {
                    throw new IllegalStateException("Testler yalnızca *_it veritabanını silebilir");
                }
                flyway.clean();
                flyway.migrate();
            };
        }
    }

    protected static final String DEMO = "demo@ornek-sirket.example";
    protected static final String DRIVER = "driver@ornek-sirket.example";
    protected static final String DRIVER_800 = "driver800@ornek-sirket.example";
    protected static final String PASSENGER_BAYRAKLI = "yolcu.bayrakli@ornek-sirket.example";
    protected static final String PASSENGER_BORNOVA = "yolcu.bornova@ornek-sirket.example";
    protected static final String PASSWORD = "123456";

    private static final HttpClient CLIENT = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private static final Map<String, String> TOKENS = new ConcurrentHashMap<>();
    protected static final ObjectMapper JSON = new ObjectMapper();

    @LocalServerPort
    protected int port;

    public record Response(int status, JsonNode body, HttpHeaders headers, String raw) {
        public String code() {
            return body == null ? null : body.path("code").asString(null);
        }
    }

    protected String token(String email) {
        return TOKENS.computeIfAbsent(email, key -> {
            Response response = send("POST", "/api/auth/login", null, Map.of("email", key, "password", PASSWORD), Map.of());
            assertEquals(200, response.status(), "login failed for " + key + ": " + response.raw());
            return response.body().path("token").asString();
        });
    }

    protected Response get(String path, String email) {
        return send("GET", path, email == null ? null : token(email), null, Map.of());
    }

    protected Response post(String path, String email, Object body) {
        return send("POST", path, email == null ? null : token(email), body, Map.of());
    }

    protected Response put(String path, String email, Object body) {
        return send("PUT", path, email == null ? null : token(email), body, Map.of());
    }

    protected Response patch(String path, String email, Object body) {
        return send("PATCH", path, email == null ? null : token(email), body, Map.of());
    }

    protected Response delete(String path, String email) {
        return send("DELETE", path, email == null ? null : token(email), null, Map.of());
    }

    protected Response withRawToken(String method, String path, String rawToken) {
        return send(method, path, rawToken, null, Map.of());
    }

    protected Response send(String method, String path, String bearer, Object body, Map<String, String> headers) {
        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                    .timeout(Duration.ofSeconds(60));
            String payload = body == null ? null : body instanceof String text ? text : JSON.writeValueAsString(body);
            builder.method(method, payload == null
                    ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8));
            if (payload != null) {
                builder.header("Content-Type", "application/json");
            }
            if (bearer != null) {
                builder.header("Authorization", "Bearer " + bearer);
            }
            headers.forEach(builder::header);
            HttpResponse<String> response = CLIENT.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            JsonNode json = null;
            String raw = response.body();
            if (raw != null && !raw.isBlank() && raw.trim().matches("^[\\[{].*")) {
                try {
                    json = JSON.readTree(raw);
                } catch (Exception ignored) {
                    // JSON değil
                }
            }
            return new Response(response.statusCode(), json, response.headers(), raw == null ? "" : raw);
        } catch (Exception exception) {
            throw new IllegalStateException(method + " " + path + " failed", exception);
        }
    }

    /** Testin kendine ait, başka testleri etkilemeyen yeni bir kullanıcı (kayıt + koşul onayı). */
    protected String registerFreshUser() {
        String email = "it-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        Response response = post("/api/auth/register", null, Map.of(
                "fullName", "Test Kullanici", "phone", "05550001122", "email", email,
                "password", "Test-Password-123", "acceptTerms", true, "acceptLocation", true));
        assertEquals(true, response.status() == 200 || response.status() == 201, "register failed: " + response.raw());
        return email;
    }

    protected String loginToken(String email, String password) {
        Response response = send("POST", "/api/auth/login", null, Map.of("email", email, "password", password), Map.of());
        assertEquals(200, response.status(), "login failed: " + response.raw());
        return response.body().path("token").asString();
    }

    protected long myId(String email) {
        return get("/api/me", email).body().path("id").asLong();
    }
}
