package com.startup.social.it;

import tools.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.stream.StreamSupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Yetki kontrolü / IDOR (OWASP A01): kullanıcı, ID'yi değiştirerek başkasının kaydına dokunamamalı.
 * Demo verisinde yolcu.bayrakli'nin driver800 rotasında ONAYLI bir talebi var; "demo" ve "bornova" bu
 * yolculukta yer almayan üçüncü kişilerdir.
 */
class AccessControlIT extends ApiIT {

    private long rideRequestId;

    @BeforeEach
    void findSeededRide() {
        Response requests = get("/api/routes/requests", PASSENGER_BAYRAKLI);
        assertEquals(200, requests.status(), requests.raw());
        JsonNode approved = StreamSupport.stream(requests.body().spliterator(), false)
                .filter(node -> "APPROVED".equals(node.path("status").asString()))
                .findFirst().orElse(null);
        assertNotNull(approved, "demo verisinde bayrakli'nin onaylı talebi olmalı: " + requests.raw());
        rideRequestId = approved.path("id").asLong();
    }

    @Test
    void outsiderCannotTouchSomeoneElsesRide() {
        long id = rideRequestId;
        assertForbidden(patch("/api/routes/requests/" + id + "/status?status=CANCELLED", DEMO, null), "başkasının talebini iptal");
        assertForbidden(post("/api/routes/requests/" + id + "/boarding", DEMO, null), "başkası adına binişi onaylama");
        assertForbidden(post("/api/routes/requests/" + id + "/boarding-pin", DEMO, Map.of("pin", "0000")), "başkasının PIN'ini deneme");
        assertForbidden(post("/api/routes/requests/" + id + "/wait", DEMO, null), "başkasının durağında bekleme");
        assertForbidden(post("/api/routes/requests/" + id + "/no-show", DEMO, null), "başkasını 'gelmedi' işaretleme");
        assertForbidden(post("/api/safety/share-links", DEMO, Map.of("rideRequestId", id)), "başkasının yolculuğunu paylaşma");
        assertForbidden(post("/api/ratings", DEMO, Map.of("rideRequestId", id, "score", 1)), "katılmadığı yolculuğu puanlama");
        long driverId = myId(DRIVER_800);
        assertForbidden(post("/api/reports", DEMO, Map.of("reportedUserId", driverId, "rideRequestId", id, "category", "RUDE")),
                "katılmadığı yolculuktan şikâyet");
    }

    @Test
    void passengerCannotApproveOwnRequestOrActAsDriver() {
        assertForbidden(patch("/api/routes/requests/" + rideRequestId + "/status?status=APPROVED", PASSENGER_BAYRAKLI, null),
                "yolcu kendi talebini onaylayamaz");
        assertForbidden(post("/api/routes/requests/" + rideRequestId + "/boarding-pin", PASSENGER_BAYRAKLI, Map.of("pin", "0000")),
                "PIN'i yalnızca sürücü girer");
    }

    @Test
    void driverNeverReceivesPassengersBoardingPin() { // demo verisinde PIN yok; asıl kanıt TransportIT.onlyThePassengerEverGetsTheCode
        Response requests = get("/api/routes/requests", DRIVER_800);
        assertEquals(200, requests.status());
        for (JsonNode request : requests.body()) {
            assertTrue(request.path("boardingPin").isMissingNode() || request.path("boardingPin").isNull(),
                    "sürücüye giden yanıtta PIN olmamalı: " + request);
        }
    }

    @Test
    void boardingPinLocksAfterFiveWrongGuesses() {
        int status = 0;
        String code = null;
        for (int attempt = 0; attempt < 7; attempt++) {
            Response response = post("/api/routes/requests/" + rideRequestId + "/boarding-pin", DRIVER_800,
                    Map.of("pin", String.format("%04d", 9000 + attempt)));
            status = response.status();
            code = response.code();
        }
        assertEquals(409, status);
        assertEquals("PIN_LOCKED", code, "5 yanlış denemeden sonra kilitlenmeli (kaba kuvvetle 10.000 olasılık denenemez)");
    }

    @Test
    void reservationsArePrivate() {
        Response events = get("/api/events", DEMO);
        assertEquals(200, events.status());
        Long reservationId = null;
        String lastError = "";
        for (JsonNode event : events.body()) {
            JsonNode packages = event.path("packages");
            String query = packages.isArray() && !packages.isEmpty() ? "?packageId=" + packages.get(0).path("id").asLong() : "";
            Response reserved = post("/api/reservations/events/" + event.path("id").asLong() + query, PASSENGER_BORNOVA, null);
            if (reserved.status() == 200) {
                reservationId = reserved.body().path("id").asLong();
                break;
            }
            lastError = reserved.status() + " " + reserved.raw();
        }
        assertNotNull(reservationId, "en az bir etkinliğe rezervasyon yapılabilmeli; son hata: " + lastError);
        assertForbiddenOrNotFound(get("/api/reservations/" + reservationId, DEMO), "başkasının rezervasyonunu okuma");
        assertForbiddenOrNotFound(post("/api/reservations/" + reservationId + "/cancel", DEMO, null), "başkasının rezervasyonunu iptal");
        Response mine = get("/api/reservations", DEMO);
        assertFalse(mine.raw().contains("\"id\":" + reservationId + ","), "başkasının rezervasyonu listemde görünmemeli");
    }

    @Test
    void personalDataStaysWithItsOwner() {
        put("/api/safety/emergency-contact", DEMO, Map.of("name", "Gizli Kisi", "phone", "05559998877"));
        Response other = get("/api/safety/emergency-contact", PASSENGER_BORNOVA);
        assertFalse(other.raw().contains("05559998877"), "başkasının acil durum kişisi görünmemeli");

        Response export = get("/api/privacy/export", PASSENGER_BORNOVA);
        assertEquals(200, export.status());
        assertFalse(export.raw().contains(DEMO), "veri dışa aktarımı yalnızca kendi verimi içermeli");
        assertFalse(export.raw().toLowerCase().contains("password"), "dışa aktarımda parola alanı olmamalı");
    }

    @Test
    void nonAdminsCannotReachAdminActions() {
        assertForbidden(get("/api/admin/reports", DEMO), "şikâyet listesi");
        assertForbidden(patch("/api/admin/reports/1", DEMO, Map.of("status", "CLOSED")), "şikâyet kapatma");
        assertForbidden(get("/api/admin/stop-hazards", DRIVER), "tehlike bildirimleri");
        assertForbidden(post("/api/events", DEMO, Map.of("title", "Sahte Etkinlik")), "etkinlik oluşturma");
        assertForbidden(post("/api/venues", DEMO, Map.of("name", "Sahte Mekan")), "mekân oluşturma");
        assertForbidden(patch("/api/drivers/applications/1/status?status=APPROVED", DEMO, null), "sürücü onaylama");
    }

    @Test
    void profileUpdateCannotSetPrivilegedFields() {
        String email = registerFreshUser();
        String token = loginToken(email, "Test-Password-123");
        send("PATCH", "/api/me/commute-locations", token, Map.of(
                "homeAddress", "Ev", "homeLatitude", 38.47, "homeLongitude", 27.11,
                "role", "ADMIN", "bonusPoints", 99999, "id", 1), Map.of());
        assertEquals(403, withRawToken("GET", "/api/admin/reports", token).status(), "role alanı yok sayılmalı");
        JsonNode me = send("GET", "/api/me", token, null, Map.of()).body();
        assertTrue(me.path("bonusPoints").asInt(0) < 99999, "puan istemciden yazılamamalı");
        assertEquals(email, me.path("email").asString(), "başka kullanıcının kaydına geçilememeli");
    }

    /** Eskiden her kayıt olan demo şirketine üye yapılıyordu; şirket yolculukları abonelik istemediği için ücret atlanıyordu. */
    @Test
    void newUserHasNoCompanyAndCannotRideWithoutSubscription() {
        String token = loginToken(registerFreshUser(), "Test-Password-123");
        JsonNode me = send("GET", "/api/me", token, null, Map.of()).body();
        assertTrue(me.path("companyId").isMissingNode() || me.path("companyId").isNull(), "kayıt şirket üyeliği vermemeli: " + me);
        assertEquals("INACTIVE", me.path("subscriptionStatus").asString());

        Response companyMode = send("PATCH", "/api/me/context", token, Map.of("activeContext", "COMPANY"), Map.of());
        assertEquals(403, companyMode.status(), companyMode.raw());
        assertEquals("COMPANY_MEMBERSHIP_REQUIRED", companyMode.code());
        assertEquals(0, send("GET", "/api/events?context=COMPANY", token, null, Map.of()).body().size(),
                "şirket etkinlikleri görünmemeli");

        long routeId = get("/api/routes/requests", PASSENGER_BAYRAKLI).body().get(0).path("routeOfferId").asLong();
        Response ride = send("POST", "/api/routes/requests", token, Map.of("routeOfferId", routeId, "requestedSeats", 1), Map.of());
        assertEquals(403, ride.status(), ride.raw());
        assertEquals("SUBSCRIPTION_REQUIRED", ride.code());
    }

    @Test
    void shareLinkRevealsOnlyMinimalDriverInfo() {
        Response link = post("/api/safety/share-links", PASSENGER_BAYRAKLI, Map.of("rideRequestId", rideRequestId));
        assertEquals(200, link.status(), link.raw());
        String token = link.body().path("token").asString();
        assertTrue(token.length() >= 30, "izleme linki tahmin edilemeyecek uzunlukta olmalı");
        Response publicView = get("/api/public/trip-share/" + token, null);
        assertEquals(200, publicView.status(), publicView.raw());
        String raw = publicView.raw().toLowerCase();
        assertFalse(raw.contains("email") || raw.contains("phone") || raw.contains("@ornek-sirket.example"),
                "izleme sayfası e-posta/telefon göstermemeli: " + publicView.raw());
        assertFalse(publicView.body().path("driverFirstName").asString("").contains(" "), "yalnızca ilk ad gösterilmeli");
    }

    private static void assertForbidden(Response response, String what) {
        assertTrue(response.status() == 403 || response.status() == 404,
                what + " engellenmeli ama durum " + response.status() + ": " + response.raw());
    }

    private static void assertForbiddenOrNotFound(Response response, String what) {
        assertForbidden(response, what);
    }
}
