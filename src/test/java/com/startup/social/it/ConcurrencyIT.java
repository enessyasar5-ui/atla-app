package com.startup.social.it;

import com.startup.social.entity.ContextType;
import com.startup.social.entity.DriverProfile;
import com.startup.social.entity.Event;
import com.startup.social.entity.EventPaymentMode;
import com.startup.social.entity.EventType;
import com.startup.social.entity.EventVisibility;
import com.startup.social.entity.User;
import com.startup.social.entity.Venue;
import com.startup.social.repository.EventRepository;
import com.startup.social.repository.VenueRepository;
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
class ConcurrencyIT extends TransportScenario {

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

    @Test
    void aWaitingPassengerIsTakenByOneDriverOnly() {
        List<Driver> drivers = List.of(driverWithActiveTrip(2), driverWithActiveTrip(2), driverWithActiveTrip(2));
        String passenger = subscribedPassenger();
        long intentId = waitingPassenger(passenger);

        List<Response> answers = atTheSameTime(3, i -> accept(drivers.get(i), intentId));
        assertEquals(1, count(answers, 200), describe(answers));
        assertEquals(1, send("GET", "/api/routes/requests", passenger, null, Map.of()).body().size(), "tek yolculuk açılmalı");

        // Sonradan gelen sürücü de alamaz
        assertEquals(409, accept(driverWithActiveTrip(2), intentId).status());
    }

    @Test
    void aCancelledWishCannotBeAccepted() {
        String passenger = subscribedPassenger();
        long intentId = waitingPassenger(passenger);
        Driver driver = driverWithActiveTrip(2);
        send("DELETE", "/api/intents/" + intentId, passenger, null, Map.of());
        assertEquals(409, accept(driver, intentId).status());
        assertEquals(0, send("GET", "/api/routes/requests", passenger, null, Map.of()).body().size());
    }

    /** Davet edilen kişinin iki yolculuğu aynı anda bitse de davet ödülü bir kez verilir. */
    @Test
    void theInviteRewardComesOnceAlsoWhenTwoRidesEndTogether() {
        User inviter = users.findByEmail(registerFreshUser()).orElseThrow();
        Driver first = driverWithActiveTrip(5);
        Driver second = driverWithActiveTrip(5);
        for (int i = 0; i < 5; i++) {
            String email = registerFreshUser();
            User invited = users.findByEmail(email).orElseThrow();
            invited.setReferredBy(inviter);
            users.save(invited);
            subscribe(invited);
            for (Driver driver : List.of(first, second)) {
                long rideId = approvedRide(driver, loginToken(email, USER_PASSWORD));
                String pin = rideRequests.findById(rideId).orElseThrow().getBoardingPin();
                assertEquals(200, send("POST", "/api/routes/requests/" + rideId + "/boarding-pin", driver.token(), Map.of("pin", pin), Map.of()).status());
            }
        }

        List<Response> answers = atTheSameTime(2, i -> send("PATCH",
                "/api/routes/" + (i == 0 ? first : second).routeId() + "/end", (i == 0 ? first : second).token(), null, Map.of()));

        assertEquals(2, count(answers, 200), describe(answers));
        assertEquals(5 * 50, users.findById(inviter.getId()).orElseThrow().getBonusPoints());
    }

    @Test
    void endingTheTripGivesEveryInvitePoint() {
        User inviter = users.findByEmail(registerFreshUser()).orElseThrow();
        Driver first = driverWithActiveTrip(3);
        Driver second = driverWithActiveTrip(3);
        for (Driver driver : List.of(first, first, first, second, second, second)) {
            String email = registerFreshUser();
            User invited = users.findByEmail(email).orElseThrow();
            invited.setReferredBy(inviter);
            users.save(invited);
            subscribe(invited);
            long rideId = approvedRide(driver, loginToken(email, USER_PASSWORD));
            String pin = rideRequests.findById(rideId).orElseThrow().getBoardingPin();
            assertEquals(200, send("POST", "/api/routes/requests/" + rideId + "/boarding-pin", driver.token(), Map.of("pin", pin), Map.of()).status());
        }

        List<Response> answers = atTheSameTime(2, i -> send("PATCH",
                "/api/routes/" + (i == 0 ? first : second).routeId() + "/end", (i == 0 ? first : second).token(), null, Map.of()));

        assertEquals(2, count(answers, 200), describe(answers));
        assertEquals(6 * 50, users.findById(inviter.getId()).orElseThrow().getBonusPoints());
    }

    // --- yardımcılar

    private long waitingPassenger(String passenger) {
        Response intent = send("POST", "/api/intents", passenger, Map.of("context", "INDIVIDUAL",
                "pickupLatitude", 38.5600, "pickupLongitude", 27.1106, "dropoffLatitude", 38.4808, "dropoffLongitude", 27.1779), Map.of());
        assertEquals(200, intent.status(), intent.raw());
        return intent.body().path("id").asLong();
    }

    private Response accept(Driver driver, long intentId) {
        return send("POST", "/api/intents/" + intentId + "/accept", driver.token(), null, Map.of());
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
