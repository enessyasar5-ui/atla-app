package com.startup.social.it;

import com.startup.social.entity.DriverProfile;
import com.startup.social.entity.RouteOffer;
import com.startup.social.entity.StopType;
import com.startup.social.entity.User;
import com.startup.social.entity.VirtualStop;
import com.startup.social.transport.road.RoutePolylineMatcher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Sürücü kabul edene kadar yolcu yalnızca semti görür: evin yeri hiçbir alandan çıkarılamamalı. */
class DriverHomeIT extends TransportScenario {

    private static final double HOME_LAT = 38.60731;
    private static final double HOME_LNG = 27.07052;
    private static final double WORK_LAT = 38.44917;
    private static final double WORK_LNG = 27.20466;
    private static final int SAFE_METERS = 90;

    private Driver driver;
    private String passenger;
    private VirtualStop home;
    private VirtualStop work;

    @BeforeEach
    void aDriverWhoLeavesFromHome() {
        driver = driverWithActiveTrip(3);
        passenger = subscribedPassenger();
        User user = users.findById(driver.userId()).orElseThrow();
        DriverProfile profile = driverProfiles.findByUserId(driver.userId()).orElseThrow();
        profile.setHomeLatitude(HOME_LAT);
        profile.setHomeLongitude(HOME_LNG);
        profile.setWorkLatitude(WORK_LAT);
        profile.setWorkLongitude(WORK_LNG);
        driverProfiles.save(profile);
        home = ownPlace(user, "Evim Kapi 5", HOME_LAT, HOME_LNG);
        work = ownPlace(user, "Isyerim", WORK_LAT, WORK_LNG);
        drive(home, work);
    }

    @Test
    void searchingShowsOnlyTheArea() {
        for (JsonNode seen : List.of(listed(passenger), match(38.5600, 27.1106, 38.4808, 27.1779))) {
            assertHomeIsHidden(seen);
            assertTrue(seen.path("routePath").size() >= 2, "yolun geri kalanı görünür");
        }
        assertEquals(WORK_LAT, listed(passenger).path("destinationLatitude").asDouble(), "iş yeri gizlenmez: yolcu orada iniyor");
        assertEquals(HOME_LAT, listed(driver.token()).path("originLatitude").asDouble(), "sürücü kendi rotasını tam görür");
    }

    @Test
    void askingAboutPointsNearTheHomeDoesNotLeadToIt() {
        assertHomeIsHidden(match(HOME_LAT, HOME_LNG, 38.4808, 27.1779));
        Response spot = call("POST", "/api/routes/" + driver.routeId() + "/own-stop", passenger,
                Map.of("latitude", HOME_LAT + 0.0002, "longitude", HOME_LNG));
        ok(spot);
        assertEquals("FORBIDDEN", spot.body().path("verdict").asString(), spot.raw());
        assertTrue(metersFromHome(spot.body().path("latitude").asDouble(), spot.body().path("longitude").asDouble()) > SAFE_METERS, spot.raw());
    }

    @Test
    void theWayHomeIsHiddenToo() {
        drive(work, home);
        JsonNode seen = listed(passenger);
        assertEquals(WORK_LAT, seen.path("originLatitude").asDouble());
        assertHomeIsHidden(seen);
    }

    @Test
    void theExactPlaceComesWithTheYesOfTheDriver() {
        Response asked = requestSeat(passenger, driver.routeId());
        ok(asked);
        long ride = asked.body().path("id").asLong();
        assertHomeIsHidden(asked.body());
        assertHomeIsHidden(ride(ride));
        Response link = call("POST", "/api/safety/share-links", passenger, Map.of("rideRequestId", ride));
        assertEquals("RIDE_NOT_APPROVED", link.code(), "paylaşma linki de sürücünün yerini gösterir");

        ok(status(ride, "APPROVED", driver.token()));
        assertEquals(HOME_LAT, ride(ride).path("originLatitude").asDouble());
        assertEquals(HOME_LAT, listed(passenger).path("originLatitude").asDouble());

        ok(call("POST", "/api/safety/share-links", passenger, Map.of("rideRequestId", ride)));
        ok(status(ride, "CANCELLED", passenger));
        assertHomeIsHidden(ride(ride));
        assertHomeIsHidden(listed(passenger));
    }

    @Test
    void theNumberOfSomeoneElsesPlaceIsNotAccepted() {
        Driver other = driverWithActiveTrip(2);
        Response asked = call("POST", "/api/routes/requests", passenger,
                Map.of("routeOfferId", other.routeId(), "requestedSeats", 1, "originStopId", home.getId()));
        assertEquals(404, asked.status(), asked.raw());
    }

    // --- yardımcılar

    private VirtualStop ownPlace(User user, String name, double latitude, double longitude) {
        VirtualStop stop = new VirtualStop();
        stop.setName(name);
        stop.setStopType(StopType.PUBLIC);
        stop.setLatitude(latitude);
        stop.setLongitude(longitude);
        stop.setRadiusMeters(150);
        stop.setActive(true);
        stop.setTemporaryStop(true);
        stop.setCreatedBy(user);
        return stops.save(stop);
    }

    private void drive(VirtualStop from, VirtualStop to) {
        RouteOffer route = routes.findById(driver.routeId()).orElseThrow();
        route.setOriginStop(from);
        route.setDestinationStop(to);
        route.setRoutePathJson(JSON.writeValueAsString(List.of(point(from.getLatitude(), from.getLongitude()),
                point(38.5600, 27.1106), point(to.getLatitude(), to.getLongitude()))));
        route.setRouteEncodedPolyline(null);
        routes.save(route);
    }

    private static Map<String, Double> point(double latitude, double longitude) {
        return Map.of("latitude", latitude, "longitude", longitude);
    }

    /** Yanıttaki her enlem/boylam çiftine bakar; hangi alanda olduğu fark etmez. */
    private static void assertHomeIsHidden(JsonNode seen) {
        String raw = seen.toString();
        assertFalse(raw.contains("Evim"), raw);
        for (String field : List.of("origin", "destination", "routeOrigin", "routeDestination", "pickup", "dropoff")) {
            JsonNode latitude = seen.path(field + "Latitude");
            if (latitude.isNumber()) {
                assertFar(latitude.asDouble(), seen.path(field + "Longitude").asDouble(), field, 1);
            }
        }
        for (JsonNode point : seen.path("routePath")) {
            assertFar(point.path("latitude").asDouble(), point.path("longitude").asDouble(), "routePath", SAFE_METERS);
        }
        for (String field : List.of("pickup", "dropoff")) {
            JsonNode latitude = seen.path(field + "Latitude");
            if (latitude.isNumber()) {
                assertFar(latitude.asDouble(), seen.path(field + "Longitude").asDouble(), field, SAFE_METERS);
            }
        }
    }

    private static void assertFar(double latitude, double longitude, String field, int meters) {
        assertTrue(metersFromHome(latitude, longitude) > meters, field + " evi gösteriyor: " + latitude + ", " + longitude);
    }

    private static double metersFromHome(double latitude, double longitude) {
        return RoutePolylineMatcher.distanceMeters(HOME_LAT, HOME_LNG, latitude, longitude);
    }

    private JsonNode listed(String token) {
        return find(call("GET", "/api/routes?context=INDIVIDUAL", token, null), "id", driver.routeId());
    }

    private JsonNode match(double pickupLat, double pickupLng, double dropLat, double dropLng) {
        return find(call("POST", "/api/routes/matches", passenger, Map.of("context", "INDIVIDUAL", "requestedSeats", 1,
                "pickupLatitude", pickupLat, "pickupLongitude", pickupLng,
                "destinationLatitude", dropLat, "destinationLongitude", dropLng)), "routeOfferId", driver.routeId());
    }

    private JsonNode ride(long id) {
        return find(call("GET", "/api/routes/requests", passenger, null), "id", id);
    }

    private Response status(long ride, String status, String token) {
        return call("PATCH", "/api/routes/requests/" + ride + "/status?status=" + status, token, null);
    }

    private static JsonNode find(Response list, String field, long id) {
        ok(list);
        for (JsonNode item : list.body()) {
            if (item.path(field).asLong() == id) {
                return item;
            }
        }
        throw new AssertionError("listede yok: " + id);
    }

    private static void ok(Response response) {
        assertEquals(200, response.status(), response.raw());
    }

    private Response call(String method, String path, String token, Object body) {
        return send(method, path, token, body, Map.of());
    }
}
