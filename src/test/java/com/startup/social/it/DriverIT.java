package com.startup.social.it;

import com.startup.social.entity.DriverProfile;
import com.startup.social.entity.Venue;
import com.startup.social.repository.VenueRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Sürücülük, Atla Puan ve yolda bekleyen yolcunun sözleşmesi, dışarıdan (HTTP) bakışla. */
class DriverIT extends TransportScenario {

    private static final Map<String, Object> WAITING_AT = Map.of("context", "INDIVIDUAL",
            "pickupLatitude", 38.5600, "pickupLongitude", 27.1106, "dropoffLatitude", 38.4808, "dropoffLongitude", 27.1779);

    @Autowired
    private VenueRepository venues;
    @Autowired
    private JdbcTemplate sql;

    // --- başvuru

    @Test
    void beforeTheApplicationTheProfileSaysSo() {
        JsonNode profile = call("GET", "/api/drivers/me", newUser(), null).body();
        assertEquals("NOT_APPLIED", profile.path("status").asString());
        assertTrue(profile.path("id").isNull());
    }

    @Test
    void anApplicationKeepsItsDataAndWaitsForAReview() {
        String user = newUser();
        String plate = plate();
        Response applied = call("POST", "/api/drivers/applications", user, application(plate));
        assertEquals(200, applied.status(), applied.raw());
        JsonNode profile = call("GET", "/api/drivers/me", user, null).body();
        assertEquals("PENDING_REVIEW", profile.path("status").asString());
        assertEquals(plate, profile.path("plateNumber").asString());
        assertEquals(3, profile.path("seatCount").asInt());
        assertEquals("Egea", profile.path("brandModel").asString());
        assertTrue(profile.path("rewardProgramEnabled").asBoolean());
        assertEquals("PENDING_REVIEW", call("GET", "/api/me", user, null).body().path("driverStatus").asString());

        // Aynı plaka ikinci kişide olamaz, kendi başvurusunu güncelleyebilir
        assertProblem(409, "PLATE_IN_USE", call("POST", "/api/drivers/applications", newUser(), application(plate)));
        assertEquals(200, call("POST", "/api/drivers/applications", user, application(plate)).status());
        assertEquals(400, call("POST", "/api/drivers/applications", newUser(), Map.of("licenseNumber", "X")).status());
    }

    @Test
    void companyDriversCollectNoPoints() {
        String user = newUser();
        Map<String, Object> application = new HashMap<>(application(plate()));
        application.put("managedByCompany", true);
        JsonNode profile = call("POST", "/api/drivers/applications", user, application).body();
        assertFalse(profile.path("rewardProgramEnabled").asBoolean());
        assertEquals(0, profile.path("rewardPointsPerPassenger").asInt());
    }

    @Test
    void homeAndWorkAreSavedForTheDriver() {
        Driver driver = driverWithActiveTrip(1);
        Response saved = call("PATCH", "/api/drivers/me/commute-locations", driver.token(),
                Map.of("homeAddress", "Ev adresi", "homeLatitude", 38.47, "homeLongitude", 27.11));
        assertEquals(200, saved.status(), saved.raw());
        assertEquals("Ev adresi", saved.body().path("homeAddress").asString());
        assertEquals(38.47, saved.body().path("homeLatitude").asDouble());
        assertTrue(saved.body().path("workLatitude").isNull());
        assertEquals(400, call("PATCH", "/api/drivers/me/commute-locations", driver.token(),
                Map.of("homeLatitude", 138.0, "homeLongitude", 27.0)).status());
        assertProblem(403, "DRIVER_PROFILE_REQUIRED", call("PATCH", "/api/drivers/me/commute-locations", newUser(),
                Map.of("homeLatitude", 38.0, "homeLongitude", 27.0)));
    }

    // --- puan

    @Test
    void pointsAreSpentAtAVenueAndNeverBelowZero() {
        Driver driver = driverWithActiveTrip(1);
        DriverProfile profile = driverProfiles.findByUserId(driver.userId()).orElseThrow();
        profile.setRewardPointBalance(50);
        driverProfiles.save(profile);
        long venue = venue(true);

        assertProblem(409, "NOT_ENOUGH_POINTS", redeem(driver.token(), venue, 51));
        assertEquals(400, redeem(driver.token(), venue, 0).status());
        assertEquals(409, redeem(driver.token(), venue(false), 10).status());
        assertEquals(404, redeem(driver.token(), 999999999, 10).status());
        assertProblem(403, "DRIVER_PROFILE_REQUIRED", redeem(newUser(), venue, 10));

        Response spent = redeem(driver.token(), venue, 30);
        assertEquals(200, spent.status(), spent.raw());
        assertEquals(20, spent.body().path("rewardPointBalance").asInt());
        assertEquals(30, spent.body().path("totalRewardPointsSpent").asInt());
        assertEquals(List.of(-30), sql.queryForList("select points_delta from driver_point_transactions where driver_profile_id = ?",
                Integer.class, profile.getId()), "her harcama deftere bir satır yazar");
    }

    // --- yolda bekleyen yolcu

    @Test
    void aPassengerHasOneWishAtATime() {
        String passenger = subscribedPassenger();
        assertEquals(204, call("GET", "/api/intents/me", passenger, null).status());
        long first = waiting(passenger);
        assertEquals(first, call("GET", "/api/intents/me", passenger, null).body().path("id").asLong());
        long second = waiting(passenger);
        assertNotEquals(first, second);
        assertEquals(second, call("GET", "/api/intents/me", passenger, null).body().path("id").asLong());
        assertEquals(409, accept(driverWithActiveTrip(1), first).status(), "eski istek kapanmış olmalı");

        assertEquals(403, call("DELETE", "/api/intents/" + second, newUser(), null).status());
        assertEquals(204, call("DELETE", "/api/intents/" + second, passenger, null).status());
        assertEquals(204, call("GET", "/api/intents/me", passenger, null).status());
    }

    @Test
    void aWishThatAlreadyMetARouteIsReplacedToo() {
        String passenger = subscribedPassenger();
        long first = waiting(passenger);
        // Sefer başlayınca yoldaki istekler rotayla eşleşir (MATCHED)
        Driver driver = driverWithActiveTrip(2);
        assertEquals(200, call("PATCH", "/api/routes/" + driver.routeId() + "/end", driver.token(), null).status());
        assertEquals(200, call("POST", "/api/routes/" + driver.routeId() + "/start", driver.token(), null).status());
        assertEquals("MATCHED", sql.queryForObject("select status from passenger_intents where id = ?", String.class, first));
        // Rotanın geçtiği nokta kayıtlı ama yolcuya söylenmez: sürücünün evinin önü olabilir
        assertEquals(1, sql.queryForObject("select count(*) from passenger_intents where id = ? and snapped_pickup_latitude is not null", Integer.class, first));
        assertTrue(call("GET", "/api/intents/me", passenger, null).body().path("snappedPickupLatitude").isNull());

        long second = waiting(passenger);
        assertEquals(409, accept(driver, first).status(), "yolcu yeni istek açtı, eskisi alınamaz");
        assertEquals(200, accept(driverWithActiveTrip(2), second).status());
    }

    @Test
    void aDriverWithoutATripCannotTakeAnybody() {
        long wish = waiting(subscribedPassenger());
        Driver driver = driverWithActiveTrip(1);
        assertEquals(200, call("PATCH", "/api/routes/" + driver.routeId() + "/end", driver.token(), null).status());
        assertProblem(409, "NO_ACTIVE_TRIP", accept(driver, wish));
        assertEquals(200, accept(driverWithActiveTrip(1), wish).status(), "başarısız deneme yolcuyu harcamaz");
    }

    // --- yardımcılar

    private static Map<String, Object> application(String plate) {
        return Map.of("licenseNumber", "EHL-9", "plateNumber", plate, "seatCount", 3, "vehicleType", "Sedan",
                "brandModel", "Egea", "color", "Gri", "insurancePolicyNumber", "POL-9");
    }

    private static String plate() {
        return "35 S " + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
    }

    private long venue(boolean acceptsPoints) {
        Venue venue = new Venue();
        venue.setName("Puan mekanı");
        venue.setAddress("İzmir");
        venue.setContactEmail("mekan@example.com");
        venue.setAcceptsDriverPoints(acceptsPoints);
        return venues.save(venue).getId();
    }

    private Response redeem(String token, long venue, int points) {
        return call("POST", "/api/drivers/me/point-redemptions", token, Map.of("venueId", venue, "points", points));
    }

    private long waiting(String passenger) {
        Response wish = call("POST", "/api/intents", passenger, WAITING_AT);
        assertEquals(200, wish.status(), wish.raw());
        return wish.body().path("id").asLong();
    }

    private Response accept(Driver driver, long wish) {
        return call("POST", "/api/intents/" + wish + "/accept", driver.token(), null);
    }

    private String newUser() {
        return loginToken(registerFreshUser(), USER_PASSWORD);
    }

    private Response call(String method, String path, String token, Object body) {
        return send(method, path, token, body, Map.of());
    }

    private static void assertProblem(int status, String code, Response response) {
        assertEquals(List.of(status, code), List.of(response.status(), String.valueOf(response.code())), response.raw());
    }
}
