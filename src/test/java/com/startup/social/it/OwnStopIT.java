package com.startup.social.it;

import com.startup.social.entity.RouteOffer;
import com.startup.social.entity.User;
import com.startup.social.entity.VirtualStop;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Yolcu biniş noktasını kendisi seçer: yasak yerde olmaz, belirsiz yolda uyarıyı onaylaması gerekir,
 * itirazı ancak yönetici onaylarsa yer açılır.
 */
class OwnStopIT extends TransportScenario {

    // Rotanın (yaklaşık 21 km düz çizgi) oranı olarak noktalar
    private static final double CITY_STREET = 0.07;
    private static final double MOTORWAY = 0.24;
    private static final double FAST_ROAD = 0.43;
    private static final double UNCLEAR = 0.64;

    private Driver driver;
    private String passenger;
    private VirtualStop origin;
    private VirtualStop destination;

    @BeforeEach
    void routeWithEveryKindOfRoad() {
        driver = driverWithActiveTrip(3);
        passenger = subscribedPassenger();
        origin = stops.findFirstByName("Menemen Gar").orElseThrow();
        destination = stops.findFirstByName("Turkcell Merkez").orElseThrow();
        RouteOffer route = routes.findById(driver.routeId()).orElseThrow();
        route.setRouteStepsJson(JSON.writeValueAsString(List.of(
                step(0, 3_000, "DEPART", "Yalı Blv. yönünden Güney yönünde ilerleyin"),
                step(3_000, 7_000, "MERGE", "İzmir Çevre Yolu/O-30/E87 girin"),
                step(7_000, 11_000, "STRAIGHT", "Yeşildere Cd./D300/D550 boyunca ilerleyin"),
                step(11_000, 16_000, "STRAIGHT", "Anadolu Cd./D550 boyunca ilerleyin"), // Google'ın diliyle Altınyol
                step(16_000, 22_000, "STRAIGHT", "Ankara Cd. Yanyolu girin"))));
        routes.save(route);
    }

    @Test
    void everyKindOfRoadGetsItsOwnAnswer() {
        assertVerdict("ALLOWED", null, check(CITY_STREET, 0));
        assertVerdict("FORBIDDEN", "NO_STOP", check(MOTORWAY, 0));
        assertVerdict("FORBIDDEN", "FAST_ROAD", check(FAST_ROAD, 0));
        assertVerdict("DOUBTFUL", "UNCLEAR_ROAD", check(UNCLEAR, 0));
        assertVerdict("FORBIDDEN", "NOT_ON_ROUTE", check(CITY_STREET, 0.01));
    }

    @Test
    void theRideStartsExactlyWhereThePassengerWants() {
        Response ride = ask(passenger, CITY_STREET, true, false);
        assertEquals(200, ride.status(), ride.raw());
        assertEquals("ALLOWED", ride.body().path("ownPickup").asString());
        assertEquals(latitude(CITY_STREET), ride.body().path("originLatitude").asDouble(), 0.0002);

        // Onayla rota yeniden çizilir; yolcunun noktası kaymamalı
        long id = ride.body().path("id").asLong();
        Response approved = call("PATCH", "/api/routes/requests/" + id + "/status?status=APPROVED", driver.token(), null);
        assertEquals(200, approved.status(), approved.raw());
        assertEquals("ALLOWED", approved.body().path("ownPickup").asString(), "sürücü, yeri yolcunun seçtiğini görür");
        assertEquals(latitude(CITY_STREET), approved.body().path("originLatitude").asDouble(), 0.0002);
    }

    @Test
    void anUnclearRoadNeedsAConfirmedWarning() {
        Response withoutWarning = ask(passenger, UNCLEAR, true, false);
        assertEquals(409, withoutWarning.status(), withoutWarning.raw());
        assertEquals("OWN_STOP_NEEDS_CONFIRMATION", withoutWarning.code());

        Response confirmed = ask(passenger, UNCLEAR, true, true);
        assertEquals(200, confirmed.status(), confirmed.raw());
        assertEquals("DOUBTFUL", confirmed.body().path("ownPickup").asString());
    }

    @Test
    void aForbiddenPlaceStaysForbiddenEvenWithTheConfirmation() {
        for (double place : List.of(MOTORWAY, FAST_ROAD)) {
            Response ride = ask(passenger, place, true, true);
            assertEquals(409, ride.status(), ride.raw());
            assertEquals("OWN_STOP_FORBIDDEN", ride.code());
        }
    }

    @Test
    void theAppItselfNeverChoosesTheUnclearRoad() {
        Response ride = ask(passenger, UNCLEAR, false, false);
        if (ride.status() == 200) {
            assertTrue(ride.body().path("ownPickup").isNull());
            JsonNode there = place(ride.body().path("originLatitude").asDouble(), ride.body().path("originLongitude").asDouble());
            assertTrue(!"DOUBTFUL".equals(there.path("verdict").asString()) || rideStartsAtBusStop(ride.body()),
                    "uygulama belirsiz yolda yalnızca otobüs durağı seçebilir: " + ride.raw());
        }
    }

    @Test
    void atNightTheAppAvoidsSideStreetsAndThePassengerMustConfirmOne() {
        RouteOffer route = routes.findById(driver.routeId()).orElseThrow();
        route.setRouteStepsJson(JSON.writeValueAsString(List.of(step(0, 22_000, "STRAIGHT", "295. Sk. boyunca ilerleyin"))));
        routes.save(route);
        assertVerdict("ALLOWED", null, check(CITY_STREET, 0));

        TIME_OF_DAY.set(java.time.LocalTime.of(23, 0));
        try {
            assertVerdict("DOUBTFUL", "NIGHT_SIDE_STREET", check(CITY_STREET, 0));
            Response chosenByTheApp = ask(passenger, CITY_STREET, false, false);
            assertTrue(chosenByTheApp.status() == 409 || rideStartsAtBusStop(chosenByTheApp.body()), chosenByTheApp.raw());
            String other = subscribedPassenger();
            assertEquals("OWN_STOP_NEEDS_CONFIRMATION", ask(other, CITY_STREET, true, false).code());
            assertEquals(200, ask(other, CITY_STREET, true, true).status());
        } finally {
            TIME_OF_DAY.set(java.time.LocalTime.NOON);
        }
    }

    @Test
    void anObjectionOpensThePlaceOnlyAfterAnAdminAgrees() {
        Map<String, Object> objection = Map.of("latitude", latitude(FAST_ROAD), "longitude", longitude(FAST_ROAD),
                "reason", "FAST_ROAD", "note", "Burada cep var");
        Response sent = call("POST", "/api/stop-objections", passenger, objection);
        assertEquals(200, sent.status(), sent.raw());
        long id = sent.body().path("id").asLong();
        assertVerdict("FORBIDDEN", "FAST_ROAD", check(FAST_ROAD, 0));

        assertEquals(403, call("PATCH", "/api/admin/stop-objections/" + id, passenger, Map.of("status", "APPROVED")).status());
        assertEquals(403, call("GET", "/api/admin/stop-objections", passenger, null).status());

        String admin = admin();
        assertTrue(call("GET", "/api/admin/stop-objections", admin, null).raw().contains("Burada cep var"));
        assertEquals(200, call("PATCH", "/api/admin/stop-objections/" + id, admin, Map.of("status", "APPROVED")).status());
        assertVerdict("ALLOWED", null, check(FAST_ROAD, 0));
        assertVerdict("FORBIDDEN", "NO_STOP", check(MOTORWAY, 0));
        // Yalnız 30 m çevresi açılır (1 derece enlem 111.320 m)
        assertVerdict("ALLOWED", null, place(latitude(FAST_ROAD) + 20 / 111_320.0, longitude(FAST_ROAD)));
        assertVerdict("FORBIDDEN", "FAST_ROAD", place(latitude(FAST_ROAD) + 45 / 111_320.0, longitude(FAST_ROAD)));

        // Test veritabanı ortak: diğer testler için yeri yeniden kapat
        assertEquals(200, call("PATCH", "/api/admin/stop-objections/" + id, admin, Map.of("status", "REJECTED")).status());
        assertVerdict("FORBIDDEN", "FAST_ROAD", check(FAST_ROAD, 0));
    }

    @Test
    void onePersonCannotFloodUsWithObjections() {
        Map<String, Object> objection = Map.of("latitude", 38.1, "longitude", 27.1);
        for (int i = 0; i < 5; i++) {
            assertEquals(200, call("POST", "/api/stop-objections", passenger, objection).status());
        }
        Response sixth = call("POST", "/api/stop-objections", passenger, objection);
        assertEquals(409, sixth.status());
        assertEquals("TOO_MANY_OBJECTIONS", sixth.code());
        assertEquals(401, call("POST", "/api/stop-objections", null, objection).status());
    }

    // --- yardımcılar

    private static Map<String, Object> step(double start, double end, String maneuver, String text) {
        return Map.of("startMeters", start, "endMeters", end, "maneuver", maneuver, "instructions", text);
    }

    private double latitude(double part) {
        return origin.getLatitude() + part * (destination.getLatitude() - origin.getLatitude());
    }

    private double longitude(double part) {
        return origin.getLongitude() + part * (destination.getLongitude() - origin.getLongitude());
    }

    private JsonNode check(double part, double sideways) {
        return place(latitude(part) + sideways, longitude(part) + sideways);
    }

    private JsonNode place(double latitude, double longitude) {
        Response answer = call("POST", "/api/routes/" + driver.routeId() + "/own-stop", passenger,
                Map.of("latitude", latitude, "longitude", longitude));
        assertEquals(200, answer.status(), answer.raw());
        return answer.body();
    }

    private Response ask(String token, double part, boolean own, boolean confirmed) {
        Map<String, Object> body = new HashMap<>(Map.of("routeOfferId", driver.routeId(), "requestedSeats", 1,
                "pickupLatitude", latitude(part), "pickupLongitude", longitude(part), "pickupName", "Benim yerim",
                "destinationLatitude", latitude(0.9), "destinationLongitude", longitude(0.9)));
        body.put("ownPickup", own);
        body.put("ownPickupConfirmed", confirmed);
        return call("POST", "/api/routes/requests", token, body);
    }

    private boolean rideStartsAtBusStop(JsonNode ride) {
        // Otobüs durağı yolun kenarındadır; caddeden seçilen nokta ise tam çizginin üstünde olur
        return place(ride.path("originLatitude").asDouble(), ride.path("originLongitude").asDouble()).path("walkMeters").asInt() > 0;
    }

    private String admin() {
        String email = registerFreshUser();
        User user = users.findByEmail(email).orElseThrow();
        user.setRole("ADMIN");
        users.save(user);
        return loginToken(email, USER_PASSWORD);
    }

    private static void assertVerdict(String verdict, String reason, JsonNode answer) {
        assertEquals(verdict, answer.path("verdict").asString(), answer.toString());
        assertEquals(reason == null ? "" : reason, answer.path("reason").asString(""), answer.toString());
    }

    private Response call(String method, String path, String token, Object body) {
        return send(method, path, token, body, Map.of());
    }
}
