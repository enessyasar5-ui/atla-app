package com.startup.social.it;

import com.startup.social.entity.VirtualStop;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** feature/ altındaki modüllerin sözleşmesi, dışarıdan: puan, paylaşma ve acil durum, "burada durulmaz", bildirim aboneliği. */
class RideFeaturesIT extends TransportScenario {

    private static final String ADMIN = "yonetici@ornek-sirket.example";

    @Autowired
    private JdbcTemplate sql;

    @Test
    void aRideIsRatedOnceByEachSideAndOnlyAfterItHappened() {
        Driver driver = driverWithActiveTrip(2);
        String passenger = subscribedPassenger();
        long ride = approvedRide(driver, passenger);
        assertProblem(409, "NOT_RATEABLE", rate(passenger, ride, 5));

        board(driver, passenger, ride);
        assertTrue(call("GET", "/api/ratings/pending", passenger, null).raw().contains("\"rideRequestId\":" + ride + ","));
        assertProblem(400, "INVALID_RATING", rate(passenger, ride, 6));
        Response rated = rate(passenger, ride, 4);
        assertEquals(200, rated.status(), rated.raw());
        assertEquals(driver.userId(), rated.body().path("userId").asLong(), "yolcu sürücüyü puanlar");
        assertEquals(4.0, rated.body().path("average").asDouble());
        assertProblem(409, "ALREADY_RATED", rate(passenger, ride, 1));
        assertFalse(call("GET", "/api/ratings/pending", passenger, null).raw().contains("\"rideRequestId\":" + ride + ","));

        assertEquals(200, rate(driver.token(), ride, 5).status(), "sürücü de yolcuyu puanlar");
    }

    @Test
    void theSharedLinkLivesOnlyAsLongAsTheRide() {
        Driver driver = driverWithActiveTrip(2);
        String passenger = subscribedPassenger();
        long ride = requestSeat(passenger, driver.routeId()).body().path("id").asLong();
        Response early = call("POST", "/api/safety/emergency", passenger, Map.of("rideRequestId", ride, "latitude", 38.5, "longitude", 27.1));
        assertEquals(200, early.status(), "acil durum her zaman çalışır");
        assertTrue(early.body().path("shareUrl").isNull(), "kabul edilmeden sürücünün yeri paylaşılmaz");
        assertFalse(early.body().path("smsSent").asBoolean(), "SMS sağlayıcısı yokken 'gönderildi' denmez");

        assertEquals(200, status(ride, "APPROVED", driver.token()).status());
        String token = call("POST", "/api/safety/share-links", passenger, Map.of("rideRequestId", ride)).body().path("token").asString();
        assertEquals(200, get("/api/public/trip-share/" + token, null).status());

        board(driver, passenger, ride);
        assertEquals("ON_BOARD", get("/api/public/trip-share/" + token, null).body().path("status").asString());
        assertEquals(200, status(ride, "COMPLETED", driver.token()).status());
        assertProblem(404, "LINK_EXPIRED", get("/api/public/trip-share/" + token, null));
    }

    @Test
    void threeDriversOrAnAdminCloseADangerousPlace() {
        VirtualStop start = stops.findFirstByName("Menemen Gar").orElseThrow();
        VirtualStop end = stops.findFirstByName("Turkcell Merkez").orElseThrow();
        Map<String, Object> place = Map.of("latitude", start.getLatitude() + 0.77 * (end.getLatitude() - start.getLatitude()),
                "longitude", start.getLongitude() + 0.77 * (end.getLongitude() - start.getLongitude()));
        Driver driver = driverWithActiveTrip(2);
        String passenger = subscribedPassenger();
        assertEquals(403, call("POST", "/api/stop-hazards", passenger, place).status(), "yalnızca onaylı sürücü bildirir");

        List<Long> reports = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            reports.add(reportPlace(driver.token(), place)); // aynı kişi iki kez: bir sayılır
        }
        reports.add(reportPlace(driverWithActiveTrip(1).token(), place));
        assertEquals("ALLOWED", verdict(driver, passenger, place), "iki farklı sürücü yetmez");
        reports.add(reportPlace(driverWithActiveTrip(1).token(), place));
        assertEquals("FORBIDDEN", verdict(driver, passenger, place));

        reports.forEach(id -> review(id, "REJECTED"));
        assertEquals("ALLOWED", verdict(driver, passenger, place), "yönetici bildirimleri geri çevirdi");
        review(reports.getFirst(), "CONFIRMED");
        assertEquals("FORBIDDEN", verdict(driver, passenger, place), "yöneticinin onayı tek başına yeter");
        review(reports.getFirst(), "REJECTED"); // başka testlerin yolunu kapatmasın
    }

    @Test
    void aDeviceIsRemovedOnlyByItsOwner() {
        String owner = subscribedPassenger();
        String endpoint = "https://push.example/" + System.nanoTime();
        Map<String, Object> device = Map.of("endpoint", endpoint, "keys", Map.of("p256dh", "anahtar", "auth", "gizli"));
        assertTrue(call("GET", "/api/push/public-key", owner, null).body().path("publicKey").isNull(), "anahtar yoksa bildirim kapalıdır");
        assertProblem(400, "INVALID_SUBSCRIPTION", call("POST", "/api/push/subscriptions", owner, Map.of("endpoint", "http://push.example/a",
                "keys", Map.of("p256dh", "anahtar", "auth", "gizli"))));
        assertEquals(204, call("POST", "/api/push/subscriptions", owner, device).status());
        assertEquals(204, call("POST", "/api/push/subscriptions", owner, device).status());
        assertEquals(1, devices(endpoint), "aynı cihaz iki kez yazılmaz");

        call("DELETE", "/api/push/subscriptions", subscribedPassenger(), Map.of("endpoint", endpoint));
        assertEquals(1, devices(endpoint), "başkası silemez");
        call("DELETE", "/api/push/subscriptions", owner, Map.of("endpoint", endpoint));
        assertEquals(0, devices(endpoint));
    }

    // --- yardımcılar

    private int devices(String endpoint) {
        return sql.queryForObject("select count(*) from push_subscriptions where endpoint = ?", Integer.class, endpoint);
    }

    private Response rate(String token, long ride, int score) {
        return call("POST", "/api/ratings", token, Map.of("rideRequestId", ride, "score", score, "tags", List.of("KIBAR")));
    }

    private Response status(long ride, String status, String token) {
        return call("PATCH", "/api/routes/requests/" + ride + "/status?status=" + status, token, null);
    }

    private void board(Driver driver, String passenger, long ride) {
        String pin = null;
        for (var mine : call("GET", "/api/routes/requests", passenger, null).body()) {
            if (mine.path("id").asLong() == ride) {
                pin = mine.path("boardingPin").asString();
            }
        }
        Response boarded = call("POST", "/api/routes/requests/" + ride + "/boarding-pin", driver.token(), Map.of("pin", String.valueOf(pin)));
        assertEquals(200, boarded.status(), boarded.raw());
    }

    private long reportPlace(String driver, Map<String, Object> place) {
        Response report = call("POST", "/api/stop-hazards", driver, place);
        assertEquals(200, report.status(), report.raw());
        return report.body().path("id").asLong();
    }

    private void review(long id, String status) {
        Response reviewed = patch("/api/admin/stop-hazards/" + id, ADMIN, Map.of("status", status));
        assertEquals(200, reviewed.status(), reviewed.raw());
    }

    private String verdict(Driver driver, String passenger, Map<String, Object> place) {
        Response spot = call("POST", "/api/routes/" + driver.routeId() + "/own-stop", passenger, place);
        assertEquals(200, spot.status(), spot.raw());
        return spot.body().path("verdict").asString();
    }

    private static void assertProblem(int status, String code, Response response) {
        assertEquals(List.of(status, code), List.of(response.status(), String.valueOf(response.code())), response.raw());
    }

    private Response call(String method, String path, String token, Object body) {
        return send(method, path, token, body, Map.of());
    }
}
