package com.startup.social.it;

import com.startup.social.entity.ContextType;
import com.startup.social.entity.DriverApplicationStatus;
import com.startup.social.entity.DriverProfile;
import com.startup.social.entity.RouteOffer;
import com.startup.social.entity.Subscription;
import com.startup.social.entity.TripSession;
import com.startup.social.entity.TripSessionStatus;
import com.startup.social.entity.User;
import com.startup.social.entity.VirtualStop;
import com.startup.social.repository.DriverProfileRepository;
import com.startup.social.repository.RideRequestRepository;
import com.startup.social.repository.RouteOfferRepository;
import com.startup.social.repository.SubscriptionPlanRepository;
import com.startup.social.repository.SubscriptionRepository;
import com.startup.social.repository.TripSessionRepository;
import com.startup.social.repository.UserRepository;
import com.startup.social.repository.VirtualStopRepository;
import org.springframework.beans.factory.annotation.Autowired;
import java.time.LocalDateTime;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Ulaşım testlerinin ortak kurulumu: her test kendi sürücüsünü, rotasını ve abonelikli yolcularını kurar. */
abstract class TransportScenario extends ApiIT {

    protected static final String USER_PASSWORD = "Test-Password-123";

    @Autowired
    protected UserRepository users;
    @Autowired
    protected DriverProfileRepository driverProfiles;
    @Autowired
    protected VirtualStopRepository stops;
    @Autowired
    protected RouteOfferRepository routes;
    @Autowired
    protected TripSessionRepository trips;
    @Autowired
    protected RideRequestRepository rideRequests;
    @Autowired
    protected SubscriptionPlanRepository plans;
    @Autowired
    protected SubscriptionRepository subscriptions;
    protected record Driver(long userId, long routeId, String token) {
    }

    protected Driver driverWithActiveTrip(int seats) {
        String email = registerFreshUser();
        User user = users.findByEmail(email).orElseThrow();

        DriverProfile profile = new DriverProfile();
        profile.setUser(user);
        profile.setLicenseNumber("IT-" + user.getId());
        profile.setRewardProgramEnabled(true);
        profile.setRewardPointsPerPassenger(10);
        profile.setPointValueInTry(1);
        profile.setStatus(DriverApplicationStatus.APPROVED);
        profile.setUpdatedAt(LocalDateTime.now());
        driverProfiles.save(profile);

        VirtualStop origin = stops.findFirstByName("Menemen Gar").orElseThrow();
        VirtualStop destination = stops.findFirstByName("Turkcell Merkez").orElseThrow();
        RouteOffer route = new RouteOffer();
        route.setDriver(user);
        route.setContext(ContextType.INDIVIDUAL);
        route.setDepartureTime(LocalDateTime.now().plusMinutes(30));
        route.setOriginStop(origin);
        route.setDestinationStop(destination);
        route.setAvailableSeats(seats);
        route.setRoutePathJson("[{\"latitude\":" + origin.getLatitude() + ",\"longitude\":" + origin.getLongitude()
                + "},{\"latitude\":" + destination.getLatitude() + ",\"longitude\":" + destination.getLongitude() + "}]");
        route.setRouteDistanceMeters(20_000);
        route.setRouteDurationSeconds(1_800);
        route.setRoutingProvider("it");
        route.setRoutingComputedAt(LocalDateTime.now());
        RouteOffer saved = routes.save(route);

        TripSession trip = new TripSession();
        trip.setRouteOffer(saved);
        trip.setDriver(user);
        trip.setStatus(TripSessionStatus.STARTED);
        trip.setStartedAt(LocalDateTime.now());
        trips.save(trip);
        return new Driver(user.getId(), saved.getId(), loginToken(email, USER_PASSWORD));
    }

    protected String subscribedPassenger() {
        String email = registerFreshUser();
        subscribe(users.findByEmail(email).orElseThrow());
        return loginToken(email, USER_PASSWORD);
    }

    protected void subscribe(User user) {
        Subscription subscription = new Subscription();
        subscription.setUser(user);
        subscription.setPlan(plans.findAll().get(0));
        subscription.setStatus("ACTIVE");
        subscription.setStartDate(LocalDateTime.now().minusDays(1));
        subscription.setEndDate(LocalDateTime.now().plusDays(6));
        subscriptions.save(subscription);
    }

    protected Response requestSeat(String passengerToken, long routeId) {
        return send("POST", "/api/routes/requests", passengerToken, Map.of("routeOfferId", routeId, "requestedSeats", 1), Map.of());
    }

    protected long approvedRide(Driver driver, String passengerToken) {
        Response request = requestSeat(passengerToken, driver.routeId());
        assertEquals(200, request.status(), request.raw());
        long rideId = request.body().path("id").asLong();
        Response approved = send("PATCH", "/api/routes/requests/" + rideId + "/status?status=APPROVED", driver.token(), null, Map.of());
        assertEquals(200, approved.status(), approved.raw());
        return rideId;
    }
}
