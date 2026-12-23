package com.startup.social.it;

import com.startup.social.entity.RideRequest;
import com.startup.social.entity.RideRequestStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Kim kiminle yolculuk edebilir: engelleme ve tekrar sınırı, dışarıdan (HTTP) bakışla. */
class PairingIT extends TransportScenario {

    private static final Map<String, Object> ON_THE_WAY = Map.of("context", "INDIVIDUAL", "requestedSeats", 1,
            "pickupLatitude", 38.5600, "pickupLongitude", 27.1106, "destinationLatitude", 38.4808, "destinationLongitude", 27.1779);

    @Autowired
    private JdbcTemplate sql;

    @Test
    void aBlockWorksInBothDirectionsAndTheOtherPersonIsNotTold() {
        Driver driver = driverWithActiveTrip(3);
        for (boolean driverBlocks : List.of(false, true)) {
            String passenger = subscribedPassenger();
            assertTrue(suggested(passenger).contains(driver.routeId()));
            long ride = requestSeat(passenger, driver.routeId()).body().path("id").asLong();
            ok(call("PATCH", "/api/routes/requests/" + ride + "/status?status=CANCELLED", passenger, null));

            String blocker = driverBlocks ? driver.token() : passenger;
            Response blocked = call("POST", "/api/blocks", blocker, Map.of("rideRequestId", ride));
            ok(blocked);
            assertEquals("Test", blocked.body().path("firstName").asString(), "yalnızca ilk ad");
            assertFalse(blocked.raw().contains("Kullanici"));

            assertFalse(suggested(passenger).contains(driver.routeId()));
            assertFalse(call("GET", "/api/routes?context=INDIVIDUAL", passenger, null).raw().contains("\"id\":" + driver.routeId() + ","));
            Response refused = requestSeat(passenger, driver.routeId());
            assertEquals(409, refused.status());
            assertEquals("CONFLICT", refused.code(), "yanıt engeli ele vermemeli");
            String other = driverBlocks ? passenger : driver.token();
            assertFalse(call("GET", "/api/blocks", other, null).raw().contains("\"id\":" + blocked.body().path("id").asLong() + ","), "karşı taraf engeli göremez");
            assertEquals(404, call("DELETE", "/api/blocks/" + blocked.body().path("id").asLong(), other, null).status(), "karşı taraf engeli kaldıramaz");

            assertEquals(204, call("DELETE", "/api/blocks/" + blocked.body().path("id").asLong(), blocker, null).status());
            assertTrue(suggested(passenger).contains(driver.routeId()));
        }
    }

    @Test
    void onlyPeopleWithACommonRideCanBeBlocked() {
        Driver driver = driverWithActiveTrip(1);
        String passenger = subscribedPassenger();
        long ride = requestSeat(passenger, driver.routeId()).body().path("id").asLong();
        assertEquals(404, call("POST", "/api/blocks", subscribedPassenger(), Map.of("rideRequestId", ride)).status());
        assertEquals(400, call("POST", "/api/blocks", passenger, Map.of()).status());

        long first = call("POST", "/api/blocks", passenger, Map.of("rideRequestId", ride)).body().path("id").asLong();
        assertEquals(first, call("POST", "/api/blocks", passenger, Map.of("rideRequestId", ride)).body().path("id").asLong(), "iki kez basmak bir engel açar");
    }

    @Test
    void anOpenRequestCannotBeApprovedAfterABlock() {
        Driver driver = driverWithActiveTrip(1);
        String passenger = subscribedPassenger();
        long ride = requestSeat(passenger, driver.routeId()).body().path("id").asLong();
        ok(call("POST", "/api/blocks", passenger, Map.of("rideRequestId", ride)));
        Response approval = call("PATCH", "/api/routes/requests/" + ride + "/status?status=APPROVED", driver.token(), null);
        assertEquals(List.of(409, "NOT_AVAILABLE"), List.of(approval.status(), approval.code()));
        ok(call("PATCH", "/api/routes/requests/" + ride + "/status?status=REJECTED", driver.token(), null));
    }

    @Test
    void aBlockedPersonWaitingOnTheRoadIsNotOffered() {
        Driver driver = driverWithActiveTrip(2);
        String passenger = subscribedPassenger();
        long ride = requestSeat(passenger, driver.routeId()).body().path("id").asLong();
        ok(call("PATCH", "/api/routes/requests/" + ride + "/status?status=CANCELLED", passenger, null));
        ok(call("POST", "/api/blocks", driver.token(), Map.of("rideRequestId", ride)));
        long wish = call("POST", "/api/intents", passenger, Map.of("context", "INDIVIDUAL", "pickupLatitude", 38.5600, "pickupLongitude", 27.1106,
                "dropoffLatitude", 38.4808, "dropoffLongitude", 27.1779)).body().path("id").asLong();
        assertEquals(409, call("POST", "/api/intents/" + wish + "/accept", driver.token(), null).status());
        assertEquals("OPEN", call("GET", "/api/intents/me", passenger, null).body().path("status").asString(), "yolcu beklemeye devam eder");
    }

    @Test
    void theSameTwoPeopleDoNotRideTogetherAllTheTime() {
        Driver usual = driverWithActiveTrip(3);
        Driver other = driverWithActiveTrip(3);
        String passenger = subscribedPassenger();
        long ride = approvedRide(usual, passenger);
        ok(call("PATCH", "/api/routes/requests/" + ride + "/status?status=COMPLETED", usual.token(), null));

        rodeTogetherBefore(ride, 2);
        assertFalse(match(passenger, usual).path("meetOthers").asBoolean(), "3 yolculuk sınır değildir");

        rodeTogetherBefore(ride, 1);
        assertTrue(match(passenger, usual).path("meetOthers").asBoolean());
        List<Long> order = suggested(passenger);
        assertTrue(order.indexOf(usual.routeId()) > order.indexOf(other.routeId()), "sık gidilen sürücü sona düşer: " + order);

        rodeTogetherBefore(ride, 2);
        assertFalse(suggested(passenger).contains(usual.routeId()));
        Response refused = requestSeat(passenger, usual.routeId());
        assertEquals(List.of(409, "MEET_OTHERS"), List.of(refused.status(), String.valueOf(refused.code())), refused.raw());
        assertTrue(suggested(subscribedPassenger()).contains(usual.routeId()), "başka yolcular etkilenmez");

        // İki hafta geçince sayılmaz
        sql.update("update ride_requests set created_at = ? where passenger_id = (select p from (select passenger_id p from ride_requests where id = ?) x)",
                LocalDateTime.now().minusDays(15), ride);
        assertFalse(match(passenger, usual).path("meetOthers").asBoolean());
    }

    /** Her gün aynı yolu giden iki iş arkadaşı: yolda başka kimse yoksa yolcu sürücüsüz kalmamalı. */
    @Test
    void theUsualDriverStaysWhenThereIsNobodyElse() {
        Map<String, Object> quietRoad = Map.of("context", "INDIVIDUAL", "requestedSeats", 1,
                "pickupLatitude", 38.2000, "pickupLongitude", 27.9185, "destinationLatitude", 38.1200, "destinationLongitude", 27.7815);
        Driver usual = driverWithActiveTrip(3);
        String passenger = subscribedPassenger();
        long ride = approvedRide(usual, passenger);
        ok(call("PATCH", "/api/routes/requests/" + ride + "/status?status=COMPLETED", usual.token(), null));
        rodeTogetherBefore(ride, 6);
        moveToQuietRoad(usual);

        assertTrue(usualIsSuggested(passenger, quietRoad, usual), "başka sürücü yok");

        Driver other = driverWithActiveTrip(3);
        moveToQuietRoad(other);
        assertFalse(usualIsSuggested(passenger, quietRoad, usual), "başka uygun sürücü var");
        Map<String, Object> seat = new java.util.HashMap<>(quietRoad);
        seat.put("routeOfferId", usual.routeId());
        Response refused = call("POST", "/api/routes/requests", passenger, seat);
        assertEquals(List.of(409, "MEET_OTHERS"), List.of(refused.status(), String.valueOf(refused.code())), refused.raw());

        // Diğer sürücünün yeri dolunca yolcu yine her zamanki sürücüsüyle gidebilir
        Map<String, Object> allSeats = new java.util.HashMap<>(quietRoad);
        allSeats.put("routeOfferId", other.routeId());
        allSeats.put("requestedSeats", 3);
        ok(call("POST", "/api/routes/requests", subscribedPassenger(), allSeats));
        assertTrue(usualIsSuggested(passenger, quietRoad, usual));
        ok(call("POST", "/api/routes/requests", passenger, seat));
        ok(call("PATCH", "/api/routes/" + usual.routeId() + "/end", usual.token(), null));
        ok(call("PATCH", "/api/routes/" + other.routeId() + "/end", other.token(), null));
    }

    private void moveToQuietRoad(Driver driver) {
        var route = routes.findById(driver.routeId()).orElseThrow();
        route.setRoutePathJson("[{\"latitude\":38.23,\"longitude\":27.97},{\"latitude\":38.09,\"longitude\":27.73}]");
        route.setRouteEncodedPolyline(null);
        route.setRouteStepsJson(null);
        route.setNoStopRangesJson(null);
        routes.save(route);
    }

    private boolean usualIsSuggested(String passenger, Map<String, Object> search, Driver usual) {
        Response found = call("POST", "/api/routes/matches", passenger, search);
        ok(found);
        for (JsonNode match : found.body()) {
            if (match.path("routeOfferId").asLong() == usual.routeId()) {
                assertTrue(match.path("requestable").asBoolean() && match.path("meetOthers").asBoolean(), match.toString());
                return true;
            }
        }
        return false;
    }

    private void rodeTogetherBefore(long rideId, int times) {
        RideRequest done = rideRequests.findById(rideId).orElseThrow();
        for (int i = 0; i < times; i++) {
            RideRequest copy = new RideRequest();
            copy.setRouteOffer(done.getRouteOffer());
            copy.setPassenger(done.getPassenger());
            copy.setContext(done.getContext());
            copy.setOriginStop(done.getOriginStop());
            copy.setDestinationStop(done.getDestinationStop());
            copy.setRequestedSeats(1);
            copy.setStatus(RideRequestStatus.COMPLETED);
            copy.setCreatedAt(LocalDateTime.now().minusDays(1));
            rideRequests.save(copy);
        }
    }

    private JsonNode match(String passenger, Driver driver) {
        for (JsonNode match : matches(passenger)) {
            if (match.path("routeOfferId").asLong() == driver.routeId()) {
                return match;
            }
        }
        throw new AssertionError("eşleşme listesinde yok: " + driver.routeId());
    }

    private List<Long> suggested(String passenger) {
        List<Long> ids = new ArrayList<>();
        matches(passenger).forEach(match -> ids.add(match.path("routeOfferId").asLong()));
        return ids;
    }

    private JsonNode matches(String passenger) {
        Response matches = call("POST", "/api/routes/matches", passenger, ON_THE_WAY);
        ok(matches);
        return matches.body();
    }

    private static void ok(Response response) {
        assertEquals(200, response.status(), response.raw());
    }

    private Response call(String method, String path, String token, Object body) {
        return send(method, path, token, body, Map.of());
    }
}
