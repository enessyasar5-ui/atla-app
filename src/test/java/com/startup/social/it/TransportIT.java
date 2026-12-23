package com.startup.social.it;

import com.startup.social.entity.RouteOffer;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Ulaşımın sözleşmesi, dışarıdan (HTTP) bakışla: rota aç, sefer başlat, eşleş, iste, onayla, bin, bitir.
 * İç sınıfları bilmez; içerideki kod silinip yeniden yazılsa da bu testler değişmeden geçmelidir.
 */
class TransportIT extends TransportScenario {

    // Menemen Gar -> Turkcell Merkez düz çizgisinin yaklaşık %30'u ve %80'i
    private static final double PICKUP_LAT = 38.5600, PICKUP_LNG = 27.1106;
    private static final double DROP_LAT = 38.4808, DROP_LNG = 27.1779;

    // --- rota ilanı

    @Test
    void driverPublishesARouteAndPassengersSeeItOnlyWhileTheTripRuns() {
        Driver driver = driverWithActiveTrip(3);
        String passenger = subscribedPassenger();

        JsonNode seen = findById(call("GET", "/api/routes?context=INDIVIDUAL&activeOnly=true", passenger, null).body(), driver.routeId());
        assertEquals(3, seen.path("availableSeats").asInt());
        assertEquals("Menemen Gar", seen.path("originStopName").asString());
        assertEquals("Turkcell Merkez", seen.path("destinationStopName").asString());
        assertEquals("STARTED", seen.path("activeTripStatus").asString());
        assertTrue(seen.path("activeForPassengers").asBoolean());
        assertEquals(driver.userId(), seen.path("driverId").asLong());
        assertEquals(10, seen.path("rewardPointsPerPassenger").asInt());
        assertTrue(seen.path("routePath").size() >= 2);
        assertNoContactDetails(seen);

        assertEquals(200, call("PATCH", "/api/routes/" + driver.routeId() + "/end", driver.token(), null).status());
        assertTrue(findById(call("GET", "/api/routes?context=INDIVIDUAL&activeOnly=true", passenger, null).body(), driver.routeId()) == null);
        assertFalse(findById(call("GET", "/api/routes/mine", driver.token(), null).body(), driver.routeId()) == null);
    }

    @Test
    void routeCreatedFromCoordinatesUsesTheChosenCandidate() {
        Driver driver = driverWithActiveTrip(1);
        Map<String, Object> wish = new LinkedHashMap<>(Map.of(
                "context", "INDIVIDUAL",
                "originLatitude", 38.4700, "originLongitude", 27.1200, "originName", "Ev",
                "destinationLatitude", 38.4300, "destinationLongitude", 27.1500, "destinationName", "Is"));

        Response candidates = call("POST", "/api/routes/candidates", driver.token(), wish);
        assertEquals(200, candidates.status(), candidates.raw());
        JsonNode candidate = candidates.body().get(0);
        assertFalse(candidate.path("candidateKey").asString().isBlank());
        assertTrue(candidate.path("routePath").size() >= 2);

        wish.put("selectedCandidateKey", candidate.path("candidateKey").asString());
        wish.put("availableSeats", 2);
        Response created = call("POST", "/api/routes", driver.token(), wish);
        assertEquals(200, created.status(), created.raw());
        assertEquals("Ev", created.body().path("originStopName").asString());
        assertEquals("Is", created.body().path("destinationStopName").asString());
        assertEquals(2, created.body().path("availableSeats").asInt());
        assertTrue(created.body().path("activeTripId").isNull());

        // Aynı yol ikinci kez kaydedilince yeni ilan açılmaz, var olan güncellenir
        wish.put("availableSeats", 4);
        Response again = call("POST", "/api/routes", driver.token(), wish);
        assertEquals(created.body().path("id").asLong(), again.body().path("id").asLong());
        assertEquals(4, again.body().path("availableSeats").asInt());

        wish.put("selectedCandidateKey", "eski-anahtar");
        assertProblem(409, "CANDIDATE_EXPIRED", call("POST", "/api/routes", driver.token(), wish));
    }

    @Test
    void onlyApprovedDriversPublishAndOnlyTheOwnerManages() {
        Driver driver = driverWithActiveTrip(2);
        Driver other = driverWithActiveTrip(2);
        String passenger = subscribedPassenger();
        Map<String, Object> wish = Map.of("context", "INDIVIDUAL",
                "originLatitude", 38.47, "originLongitude", 27.12, "destinationLatitude", 38.43, "destinationLongitude", 27.15);

        assertProblem(403, "DRIVER_PROFILE_REQUIRED", call("POST", "/api/routes", passenger, wish));
        assertEquals(403, call("PATCH", "/api/routes/" + driver.routeId() + "/seats?availableSeats=3", other.token(), null).status());
        assertEquals(403, call("PATCH", "/api/routes/" + driver.routeId() + "/end", other.token(), null).status());
        assertEquals(403, call("POST", "/api/routes/" + driver.routeId() + "/start", other.token(), null).status());
        assertEquals(400, call("PATCH", "/api/routes/" + driver.routeId() + "/seats?availableSeats=9", driver.token(), null).status());
    }

    @Test
    void seatsCannotGoBelowTheBookedOnes() {
        Driver driver = driverWithActiveTrip(3);
        requestSeat(subscribedPassenger(), driver.routeId());
        requestSeat(subscribedPassenger(), driver.routeId());

        assertEquals(409, call("PATCH", "/api/routes/" + driver.routeId() + "/seats?availableSeats=1", driver.token(), null).status());
        Response two = call("PATCH", "/api/routes/" + driver.routeId() + "/seats?availableSeats=2", driver.token(), null);
        assertEquals(200, two.status(), two.raw());
        assertEquals(2, two.body().path("availableSeats").asInt());
    }

    // --- sefer

    @Test
    void aDriverHasOneTripAtATimeAndStartingAgainChangesNothing() {
        Driver driver = driverWithActiveTrip(2);
        Response again = call("POST", "/api/routes/" + driver.routeId() + "/start", driver.token(), null);
        assertEquals(200, again.status(), again.raw());
        assertEquals("STARTED", again.body().path("status").asString());

        long second = secondRoute(driver);
        assertProblem(409, "TRIP_ALREADY_ACTIVE", call("POST", "/api/routes/" + second + "/start", driver.token(), null));

        Response ended = call("PATCH", "/api/routes/" + driver.routeId() + "/end", driver.token(), null);
        assertEquals("ENDED", ended.body().path("status").asString());
        assertProblem(409, "NO_ACTIVE_TRIP", call("PATCH", "/api/routes/" + driver.routeId() + "/end", driver.token(), null));
        assertEquals(200, call("POST", "/api/routes/" + second + "/start", driver.token(), null).status());
    }

    @Test
    void endingTheTripClosesEveryOpenRequest() {
        Driver driver = driverWithActiveTrip(3);
        String boardedPassenger = subscribedPassenger();
        String waitingPassenger = subscribedPassenger();
        long boarded = approvedRide(driver, boardedPassenger);
        String pin = ride(boardedPassenger, boarded).path("boardingPin").asString();
        assertEquals(200, call("POST", "/api/routes/requests/" + boarded + "/boarding-pin", driver.token(), Map.of("pin", pin)).status());
        long waiting = requestSeat(waitingPassenger, driver.routeId()).body().path("id").asLong();

        assertEquals(200, call("PATCH", "/api/routes/" + driver.routeId() + "/end", driver.token(), null).status());

        assertEquals("COMPLETED", ride(boardedPassenger, boarded).path("status").asString());
        assertEquals("CANCELLED", ride(waitingPassenger, waiting).path("status").asString());
        assertEquals(10, driverProfiles.findByUserId(driver.userId()).orElseThrow().getRewardPointBalance());
        assertProblem(409, "TRIP_NOT_STARTED", requestSeat(subscribedPassenger(), driver.routeId()));
    }

    // --- eşleşme

    @Test
    void passengerFindsTheRideWithWalkingDistancesAndFreeSeats() {
        Driver driver = driverWithActiveTrip(2);
        requestSeat(subscribedPassenger(), driver.routeId());

        JsonNode match = match(subscribedPassenger(), driver, PICKUP_LAT, PICKUP_LNG, DROP_LAT, DROP_LNG);

        assertTrue(match.path("requestable").asBoolean(), match.toString());
        assertEquals(1, match.path("remainingSeats").asInt());
        assertEquals(1, match.path("reservedSeats").asInt());
        assertTrue(match.path("pickupWalkMeters").asInt() <= 900);
        assertTrue(match.path("destinationWalkMeters").asInt() <= 1200);
        assertTrue(match.path("pickupRouteOffsetMeters").asInt() < match.path("dropoffRouteOffsetMeters").asInt());
        assertEquals("STRAIGHT_LINE", match.path("walkDistanceSource").asString());
        assertFalse(match.path("pickupPointType").asString().isBlank());
        assertNoContactDetails(match);
    }

    @Test
    void impossibleMatchesSayWhy() {
        Driver driver = driverWithActiveTrip(1);
        String passenger = subscribedPassenger();

        JsonNode backwards = match(passenger, driver, DROP_LAT, DROP_LNG, PICKUP_LAT, PICKUP_LNG);
        assertFalse(backwards.path("requestable").asBoolean());
        assertEquals("ROUTE_ORDER_MISMATCH", backwards.path("rejectionReason").asString());

        JsonNode farAway = match(passenger, driver, 38.6200, 26.9000, DROP_LAT, DROP_LNG);
        assertFalse(farAway.path("requestable").asBoolean());
        assertEquals("PICKUP_TOO_FAR", farAway.path("rejectionReason").asString());

        requestSeat(subscribedPassenger(), driver.routeId());
        assertEquals("NO_SEATS", match(passenger, driver, PICKUP_LAT, PICKUP_LNG, DROP_LAT, DROP_LNG).path("rejectionReason").asString());
        assertEquals(400, call("POST", "/api/routes/matches", passenger, Map.of("context", "INDIVIDUAL",
                "pickupLatitude", 138.0, "pickupLongitude", 27.0, "destinationLatitude", 38.4, "destinationLongitude", 27.1)).status());
    }

    @Test
    void theMatchAndTheRequestAgreeAboutTheStop() {
        Driver driver = driverWithActiveTrip(2);
        String passenger = subscribedPassenger();
        JsonNode match = match(passenger, driver, PICKUP_LAT, PICKUP_LNG, DROP_LAT, DROP_LNG);

        Response request = call("POST", "/api/routes/requests", passenger, Map.of("routeOfferId", driver.routeId(), "requestedSeats", 1,
                "pickupLatitude", PICKUP_LAT, "pickupLongitude", PICKUP_LNG, "pickupName", "Koşe",
                "destinationLatitude", DROP_LAT, "destinationLongitude", DROP_LNG));

        assertEquals(200, request.status(), request.raw());
        assertEquals("PENDING", request.body().path("status").asString());
        assertEquals("Koşe", request.body().path("originStopName").asString());
        assertEquals(match.path("pickupLatitude").asDouble(), request.body().path("originLatitude").asDouble(), 1e-6);
        assertEquals(match.path("dropoffLongitude").asDouble(), request.body().path("destinationLongitude").asDouble(), 1e-6);
        assertEquals(match.path("pickupWalkMeters").asInt(), request.body().path("pickupWalkMeters").asInt());
        assertEquals(match.path("matchQuality").asString(), request.body().path("matchQuality").asString());
    }

    // --- talep

    @Test
    void aRideFromRequestToPoints() {
        Driver driver = driverWithActiveTrip(2);
        String passenger = subscribedPassenger();
        long id = requestSeat(passenger, driver.routeId()).body().path("id").asLong();
        assertProblem(409, "ALREADY_REQUESTED", requestSeat(passenger, driver.routeId()));
        assertTrue(ride(passenger, id).path("boardingPin").isNull(), "onaydan önce PIN yok");

        assertEquals(200, call("PATCH", "/api/routes/requests/" + id + "/status?status=APPROVED", driver.token(), null).status());
        JsonNode approved = ride(passenger, id);
        assertEquals("APPROVED", approved.path("status").asString());
        assertTrue(approved.path("boardingPin").asString().matches("\\d{4}"));
        assertTrue(approved.path("boardingPinRequired").asBoolean());
        assertFalse(approved.path("passengerBoarded").asBoolean());
        assertFalse(approved.path("activeTripId").isNull());
        assertTrue(ride(driver.token(), id).path("boardingPin").isNull(), "sürücü PIN'i görmez");
        assertNoContactDetails(approved);

        String pin = approved.path("boardingPin").asString();
        Response boarded = call("POST", "/api/routes/requests/" + id + "/boarding-pin", driver.token(), Map.of("pin", pin));
        assertEquals(200, boarded.status(), boarded.raw());
        assertTrue(boarded.body().path("passengerBoarded").asBoolean());

        Response done = call("PATCH", "/api/routes/requests/" + id + "/status?status=COMPLETED", driver.token(), null);
        assertEquals("COMPLETED", done.body().path("status").asString());
        assertEquals(10, done.body().path("driverRewardPointsAwarded").asInt());
        assertEquals(10, done.body().path("driverRewardPointBalance").asInt());
        assertEquals(409, call("PATCH", "/api/routes/requests/" + id + "/status?status=CANCELLED", passenger, null).status());
    }

    /** PIN gerçekten varken bakılır: PIN'i olmayan bir yolculukta "görünmüyor" demek hiçbir şey göstermez. */
    @Test
    void onlyThePassengerEverGetsTheCode() {
        Driver driver = driverWithActiveTrip(1);
        String passenger = subscribedPassenger();
        long ride = requestSeat(passenger, driver.routeId()).body().path("id").asLong();
        String path = "/api/routes/requests/" + ride;
        Response yes = send("PATCH", path + "/status?status=APPROVED", driver.token(), null, Map.of());
        String pin = rideRequests.findById(ride).orElseThrow().getBoardingPin();
        assertEquals(4, pin.length());
        String code = "\"boardingPin\":\"" + pin + "\"";
        assertTrue(send("GET", "/api/routes/requests", passenger, null, Map.of()).raw().contains(code), "yolcu kodunu görür");

        List<Response> forTheDriver = List.of(yes,
                send("GET", "/api/routes/requests", driver.token(), null, Map.of()),
                send("POST", path + "/wait", driver.token(), null, Map.of()),
                send("POST", path + "/boarding-pin", driver.token(), Map.of("pin", pin.equals("0000") ? "1111" : "0000"), Map.of()),
                send("POST", path + "/boarding-pin", driver.token(), Map.of("pin", pin), Map.of()),
                send("PATCH", path + "/status?status=COMPLETED", driver.token(), null, Map.of()));
        for (Response answer : forTheDriver) {
            assertFalse(answer.raw().contains(code), "sürücüye giden yanıtta yolcunun kodu var: " + answer.raw());
        }
    }

    @Test
    void withoutBoardingThereAreNoPoints() {
        Driver driver = driverWithActiveTrip(1);
        long id = approvedRide(driver, subscribedPassenger());
        Response done = call("PATCH", "/api/routes/requests/" + id + "/status?status=COMPLETED", driver.token(), null);
        assertEquals(200, done.status(), done.raw());
        assertEquals(0, done.body().path("driverRewardPointsAwarded").asInt());
    }

    @Test
    void cancellingFreesTheSeatForSomebodyElse() {
        Driver driver = driverWithActiveTrip(1);
        String first = subscribedPassenger();
        String second = subscribedPassenger();
        long id = approvedRide(driver, first);
        assertProblem(409, "NOT_ENOUGH_SEATS", requestSeat(second, driver.routeId()));

        assertEquals(200, call("PATCH", "/api/routes/requests/" + id + "/status?status=CANCELLED", first, null).status());

        assertEquals(200, requestSeat(second, driver.routeId()).status());
    }

    @Test
    void noShowNeedsAWaitAtTheStop() {
        Driver driver = driverWithActiveTrip(1);
        String passenger = subscribedPassenger();
        long id = approvedRide(driver, passenger);
        assertProblem(409, "WAIT_NOT_OVER", call("POST", "/api/routes/requests/" + id + "/no-show", driver.token(), null));
        assertEquals(200, call("POST", "/api/routes/requests/" + id + "/wait", driver.token(), null).status());
        assertProblem(409, "WAIT_NOT_OVER", call("POST", "/api/routes/requests/" + id + "/no-show", driver.token(), null));

        var stored = rideRequests.findById(id).orElseThrow();
        stored.setDriverWaitStartedAt(java.time.LocalDateTime.now().minusMinutes(4));
        rideRequests.save(stored);
        Response noShow = call("POST", "/api/routes/requests/" + id + "/no-show", driver.token(), null);
        assertEquals("CANCELLED", noShow.body().path("status").asString());
    }

    // --- durak

    @Test
    void suggestedStopIsSavedAndUsable() {
        String passenger = subscribedPassenger();
        Response stop = call("POST", "/api/stops/suggestions", passenger,
                Map.of("name", "Yeni durak", "latitude", 38.4612, "longitude", 27.2101, "reason", "Yakın"));
        assertEquals(200, stop.status(), stop.raw());
        assertTrue(stop.body().path("temporaryStop").asBoolean());
        assertFalse(findById(call("GET", "/api/stops?context=INDIVIDUAL", passenger, null).body(), stop.body().path("id").asLong()) == null);
        assertEquals(0, call("GET", "/api/stops?context=COMPANY", passenger, null).body().size(), "şirketi olmayan şirket duraklarını görmez");
    }

    // --- yardımcılar

    private Response call(String method, String path, String token, Object body) {
        return send(method, path, token, body, Map.of());
    }

    private JsonNode ride(String token, long id) {
        JsonNode ride = findById(call("GET", "/api/routes/requests", token, null).body(), id);
        assertTrue(ride != null, "talep listede olmalı: " + id);
        return ride;
    }

    private JsonNode match(String passenger, Driver driver, double fromLat, double fromLng, double toLat, double toLng) {
        Response matches = call("POST", "/api/routes/matches", passenger, Map.of("context", "INDIVIDUAL", "requestedSeats", 1,
                "pickupLatitude", fromLat, "pickupLongitude", fromLng, "destinationLatitude", toLat, "destinationLongitude", toLng));
        assertEquals(200, matches.status(), matches.raw());
        for (JsonNode match : matches.body()) {
            if (match.path("routeOfferId").asLong() == driver.routeId()) {
                return match;
            }
        }
        throw new AssertionError("eşleşme listesinde yok: " + driver.routeId());
    }

    private long secondRoute(Driver driver) {
        RouteOffer first = routes.findById(driver.routeId()).orElseThrow();
        Response created = call("POST", "/api/routes", driver.token(), Map.of("context", "INDIVIDUAL",
                "originStopId", first.getDestinationStop().getId(), "destinationStopId", first.getOriginStop().getId(), "availableSeats", 2));
        assertEquals(200, created.status(), created.raw());
        return created.body().path("id").asLong();
    }

    private static JsonNode findById(JsonNode list, long id) {
        for (JsonNode node : list) {
            if (node.path("id").asLong() == id) {
                return node;
            }
        }
        return null;
    }

    private static void assertProblem(int status, String code, Response response) {
        assertEquals(List.of(status, code), List.of(response.status(), String.valueOf(response.code())), response.raw());
    }

    private static void assertNoContactDetails(JsonNode node) {
        String raw = node.toString();
        assertFalse(raw.contains("@") || raw.contains("0555"), "e-posta ya da telefon görünmemeli: " + raw);
    }
}
