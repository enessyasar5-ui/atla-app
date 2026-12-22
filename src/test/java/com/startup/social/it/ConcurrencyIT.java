package com.startup.social.it;

import com.startup.social.entity.ContextType;
import com.startup.social.entity.DriverApplicationStatus;
import com.startup.social.entity.DriverProfile;
import com.startup.social.entity.Event;
import com.startup.social.entity.EventPaymentMode;
import com.startup.social.entity.EventType;
import com.startup.social.entity.EventVisibility;
import com.startup.social.entity.RouteOffer;
import com.startup.social.entity.Subscription;
import com.startup.social.entity.TripSession;
import com.startup.social.entity.TripSessionStatus;
import com.startup.social.entity.User;
import com.startup.social.entity.Venue;
import com.startup.social.entity.VirtualStop;
import com.startup.social.repository.DriverProfileRepository;
import com.startup.social.repository.EventRepository;
import com.startup.social.repository.RideRequestRepository;
import com.startup.social.repository.RouteOfferRepository;
import com.startup.social.repository.SubscriptionPlanRepository;
import com.startup.social.repository.SubscriptionRepository;
import com.startup.social.repository.TripSessionRepository;
import com.startup.social.repository.UserRepository;
import com.startup.social.repository.VenueRepository;
import com.startup.social.repository.VirtualStopRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.IntFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Aynı anda gelen istekler: son koltuk iki kişiye verilmez, PIN sınırı paralel denemeyle aşılmaz,
 * bir yolculuğun puanı iki kez yazılmaz. Her test kendi sürücüsünü ve rotasını kurar.
 */
class ConcurrencyIT extends ApiIT {

    private static final String USER_PASSWORD = "Test-Password-123";

    @Autowired
    private UserRepository users;
    @Autowired
    private DriverProfileRepository driverProfiles;
    @Autowired
    private VirtualStopRepository stops;
    @Autowired
    private RouteOfferRepository routes;
    @Autowired
    private TripSessionRepository trips;
    @Autowired
    private RideRequestRepository rideRequests;
    @Autowired
    private SubscriptionPlanRepository plans;
    @Autowired
    private SubscriptionRepository subscriptions;
    @Autowired
    private EventRepository events;
    @Autowired
    private VenueRepository venues;

    @Test
    void lastSeatsOfARideAreNotSoldTwice() {
        Driver driver = driverWithActiveTrip(2);
        List<String> passengers = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            passengers.add(subscribedPassenger());
        }

        List<Response> answers = atTheSameTime(8, i -> requestSeat(passengers.get(i), driver.routeId()));

        assertEquals(2, count(answers, 200), "2 koltuk var: " + describe(answers));
        assertEquals(6, answers.stream().filter(answer -> "NOT_ENOUGH_SEATS".equals(answer.code())).count(), describe(answers));
    }

    @Test
    void lastPlaceOfAnEventIsNotSoldTwice() {
        Event event = new Event();
        event.setTitle("Tek kişilik etkinlik");
        event.setEventDate(LocalDateTime.now().plusDays(4));
        event.setCapacity(1);
        event.setPrepaidAmount(BigDecimal.ZERO);
        event.setContext(ContextType.INDIVIDUAL);
        event.setVisibility(EventVisibility.PUBLIC);
        event.setPaymentMode(EventPaymentMode.COMPANY_SPONSORED);
        event.setType(EventType.OTHER);
        long eventId = events.save(event).getId();
        List<String> people = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            people.add(loginToken(registerFreshUser(), USER_PASSWORD));
        }

        List<Response> answers = atTheSameTime(6, i ->
                send("POST", "/api/reservations/events/" + eventId, people.get(i), null, Map.of()));

        assertEquals(1, count(answers, 200), describe(answers));
    }

    @Test
    void parallelGuessesDoNotGetPastThePinLimit() {
        Driver driver = driverWithActiveTrip(1);
        long rideId = approvedRide(driver, subscribedPassenger());
        String realPin = rideRequests.findById(rideId).orElseThrow().getBoardingPin();

        List<Response> answers = atTheSameTime(24, i -> {
            String guess = String.format("%04d", (Integer.parseInt(realPin) + 1 + i) % 10_000);
            return send("POST", "/api/routes/requests/" + rideId + "/boarding-pin", driver.token(), Map.of("pin", guess), Map.of());
        });

        long triedGuesses = answers.stream().filter(answer -> "WRONG_PIN".equals(answer.code())).count();
        assertEquals(5, triedGuesses, "en fazla 5 tahmin değerlendirilmeli: " + describe(answers));
        assertEquals(19, answers.stream().filter(answer -> "PIN_LOCKED".equals(answer.code())).count(), describe(answers));
    }

    @Test
    void finishingARideTwiceGivesThePointsOnce() {
        Driver driver = driverWithActiveTrip(1);
        long rideId = approvedRide(driver, subscribedPassenger());
        String pin = rideRequests.findById(rideId).orElseThrow().getBoardingPin();
        Response boarded = send("POST", "/api/routes/requests/" + rideId + "/boarding-pin", driver.token(), Map.of("pin", pin), Map.of());
        assertEquals(200, boarded.status(), boarded.raw());

        List<Response> answers = atTheSameTime(6, i ->
                send("PATCH", "/api/routes/requests/" + rideId + "/status?status=COMPLETED", driver.token(), null, Map.of()));

        assertEquals(1, count(answers, 200), describe(answers));
        DriverProfile profile = driverProfiles.findByUserId(driver.userId()).orElseThrow();
        assertEquals(profile.getRewardPointsPerPassenger(), profile.getRewardPointBalance(), "puan bir kez yazılmalı");
    }

    @Test
    void finishingManyRidesAtOnceLosesNoPoints() {
        Driver driver = driverWithActiveTrip(4);
        List<Long> rides = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            long rideId = approvedRide(driver, subscribedPassenger());
            String pin = rideRequests.findById(rideId).orElseThrow().getBoardingPin();
            send("POST", "/api/routes/requests/" + rideId + "/boarding-pin", driver.token(), Map.of("pin", pin), Map.of());
            rides.add(rideId);
        }

        // Dört yolcu tek tek tamamlanırken sürücü seferi de bitiriyor
        List<Response> answers = atTheSameTime(5, i -> i < 4
                ? send("PATCH", "/api/routes/requests/" + rides.get(i) + "/status?status=COMPLETED", driver.token(), null, Map.of())
                : send("PATCH", "/api/routes/" + driver.routeId() + "/end", driver.token(), null, Map.of()));

        assertEquals(0, answers.stream().filter(answer -> answer.status() >= 500).count(), describe(answers));
        assertEquals(40, driverProfiles.findByUserId(driver.userId()).orElseThrow().getRewardPointBalance());
    }

    @Test
    void theSamePointsCannotBeSpentTwice() {
        Driver driver = driverWithActiveTrip(1);
        DriverProfile profile = driverProfiles.findByUserId(driver.userId()).orElseThrow();
        profile.setRewardPointBalance(100);
        driverProfiles.save(profile);
        long venueId = venues.findAll().stream().filter(Venue::isAcceptsDriverPoints).findFirst().orElseThrow().getId();

        List<Response> answers = atTheSameTime(6, i -> send("POST", "/api/drivers/me/point-redemptions", driver.token(),
                Map.of("venueId", venueId, "points", 100), Map.of()));

        assertEquals(1, count(answers, 200), describe(answers));
        assertEquals(0, driverProfiles.findByUserId(driver.userId()).orElseThrow().getRewardPointBalance());
    }

    // --- yardımcılar

    private record Driver(long userId, long routeId, String token) {
    }

    private Driver driverWithActiveTrip(int seats) {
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

    private String subscribedPassenger() {
        String email = registerFreshUser();
        Subscription subscription = new Subscription();
        subscription.setUser(users.findByEmail(email).orElseThrow());
        subscription.setPlan(plans.findAll().get(0));
        subscription.setStatus("ACTIVE");
        subscription.setStartDate(LocalDateTime.now().minusDays(1));
        subscription.setEndDate(LocalDateTime.now().plusDays(6));
        subscriptions.save(subscription);
        return loginToken(email, USER_PASSWORD);
    }

    private Response requestSeat(String passengerToken, long routeId) {
        return send("POST", "/api/routes/requests", passengerToken, Map.of("routeOfferId", routeId, "requestedSeats", 1), Map.of());
    }

    private long approvedRide(Driver driver, String passengerToken) {
        Response request = requestSeat(passengerToken, driver.routeId());
        assertEquals(200, request.status(), request.raw());
        long rideId = request.body().path("id").asLong();
        Response approved = send("PATCH", "/api/routes/requests/" + rideId + "/status?status=APPROVED", driver.token(), null, Map.of());
        assertEquals(200, approved.status(), approved.raw());
        return rideId;
    }

    /** Tüm istekler hazır olunca aynı anda bırakılır. */
    private static List<Response> atTheSameTime(int times, IntFunction<Response> call) {
        CountDownLatch start = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(times)) {
            List<Future<Response>> futures = new ArrayList<>();
            for (int i = 0; i < times; i++) {
                int index = i;
                futures.add(pool.submit(() -> {
                    start.await();
                    return call.apply(index);
                }));
            }
            start.countDown();
            List<Response> answers = new ArrayList<>();
            for (Future<Response> future : futures) {
                answers.add(future.get());
            }
            return answers;
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static long count(List<Response> answers, int status) {
        return answers.stream().filter(answer -> answer.status() == status).count();
    }

    private static String describe(List<Response> answers) {
        return answers.stream().map(answer -> answer.status() + ":" + answer.code()).sorted().toList().toString();
    }
}
