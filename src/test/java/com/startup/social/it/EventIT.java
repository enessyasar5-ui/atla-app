package com.startup.social.it;

import com.startup.social.entity.ContextType;
import com.startup.social.entity.Event;
import com.startup.social.entity.EventPackage;
import com.startup.social.entity.EventPaymentMode;
import com.startup.social.entity.EventType;
import com.startup.social.entity.EventVisibility;
import com.startup.social.entity.User;
import com.startup.social.repository.EventRepository;
import com.startup.social.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Etkinlik, rezervasyon ve abonelik planlarının sözleşmesi, dışarıdan (HTTP) bakışla.
 * İç sınıfları bilmez; içerideki kod silinip yeniden yazılsa da bu testler değişmeden geçmelidir.
 */
class EventIT extends ApiIT {

    @Autowired
    private EventRepository events;
    @Autowired
    private UserRepository users;
    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate sql;

    private String user;

    @BeforeEach
    void freshUser() {
        user = newUser();
    }

    // --- etkinlik

    @Test
    void anEventShowsItsPackagesAndFreePlaces() {
        long id = paidEvent(3, 5);
        assertEquals(200, reserve(newUser(), id, packageId(id, 0), false).status());

        JsonNode event = call("GET", "/api/events/" + id, user, null).body();
        assertEquals("Ucretli etkinlik", event.path("title").asString());
        assertEquals(3, event.path("capacity").asInt());
        assertEquals(1, event.path("reservedCount").asInt());
        assertEquals(2, event.path("remainingCapacity").asInt());
        assertEquals("USER_PAID", event.path("paymentMode").asString());
        assertEquals("CONCERT", event.path("type").asString());
        assertEquals(2, event.path("packages").size());
        assertEquals("Standart", event.path("packages").get(0).path("name").asString());
        assertEquals(100.0, event.path("packages").get(0).path("price").asDouble());
        assertTrue(listed("INDIVIDUAL", user, id));
        assertEquals(404, call("GET", "/api/events/999999999", user, null).status());
    }

    @Test
    void companyEventsAreOnlyForTheCompany() {
        JsonNode companyEvents = get("/api/events?context=COMPANY", DEMO).body();
        assertTrue(companyEvents.size() > 0);
        long id = companyEvents.get(0).path("id").asLong();
        assertEquals("Ornek Sirket", companyEvents.get(0).path("companyName").asString());

        assertEquals(0, call("GET", "/api/events?context=COMPANY", user, null).body().size());
        assertProblem(403, "COMPANY_MEMBERSHIP_REQUIRED", call("GET", "/api/events/" + id, user, null));
        assertProblem(403, "COMPANY_MEMBERSHIP_REQUIRED", reserve(user, id, null, false));
        assertFalse(listed("INDIVIDUAL", user, id));
    }

    /** Bir şirketin üyesi olmak, başka şirketin etkinliğini açmaz. */
    @Test
    void theEventOfAnotherCompanyIsClosedForColleaguesToo() {
        long company = call("POST", "/api/admin/companies", admin(), Map.of("name", "Baska " + System.nanoTime())).body().path("id").asLong();
        long id = event(EventPaymentMode.COMPANY_SPONSORED, 5, LocalDateTime.now().plusDays(3), false);
        sql.update("update events set context = 'COMPANY', company_id = ? where id = ?", company, id);

        assertProblem(403, "OTHER_COMPANY", get("/api/events/" + id, DEMO));
        assertProblem(403, "OTHER_COMPANY", post("/api/reservations/events/" + id, DEMO, null));
        assertFalse(listed("COMPANY", token(DEMO), id));
    }

    @Test
    void anAdminCreatesVenuesAndEvents() {
        String admin = admin();
        Response venue = call("POST", "/api/venues", admin, Map.of("name", "Yeni Mekan", "address", "Izmir", "contactEmail", "mekan@example.com"));
        assertEquals(200, venue.status(), venue.raw());
        long venueId = venue.body().path("id").asLong();
        assertTrue(venue.body().path("acceptsDriverPoints").asBoolean());
        assertEquals("Yeni Mekan", call("GET", "/api/venues/" + venueId, user, null).body().path("name").asString());

        Map<String, Object> request = new HashMap<>(Map.of("title", "Yeni etkinlik", "description", "Aciklama",
                "eventDate", LocalDateTime.now().plusDays(9).withNano(0).toString(), "capacity", 10, "prepaidAmount", 50,
                "context", "INDIVIDUAL", "visibility", "PUBLIC", "paymentMode", "USER_PAID", "venueId", venueId));
        Response event = call("POST", "/api/events", admin, request);
        assertEquals(200, event.status(), event.raw());
        assertEquals("Yeni Mekan", event.body().path("venueName").asString());
        assertEquals("OTHER", event.body().path("type").asString());
        assertTrue(listed("INDIVIDUAL", user, event.body().path("id").asLong()));

        // Paketi olmayan etkinlikte tek fiyat geçerli
        Response reservation = reserve(user, event.body().path("id").asLong(), null, false);
        assertEquals(50.0, reservation.body().path("amountToPay").asDouble());

        request.put("venueId", 999999999);
        assertEquals(404, call("POST", "/api/events", admin, request).status());
    }

    // --- rezervasyon

    @Test
    void thePackageDecidesThePriceAndComingByCarHalvesIt() {
        long id = paidEvent(5, 5);
        assertProblem(400, "PACKAGE_REQUIRED", reserve(user, id, null, false));
        assertEquals(404, reserve(user, id, 999999999L, false).status());

        Response normal = reserve(user, id, packageId(id, 1), false);
        assertEquals(200, normal.status(), normal.raw());
        assertEquals("AWAITING_PAYMENT", normal.body().path("status").asString());
        assertTrue(normal.body().path("paymentRequired").asBoolean());
        assertEquals(180.0, normal.body().path("amountToPay").asDouble());
        assertEquals("Premium", normal.body().path("packageName").asString());
        assertProblem(409, "ALREADY_RESERVED", reserve(user, id, packageId(id, 0), false));

        Response byCar = reserve(newUser(), id, packageId(id, 1), true);
        assertEquals(90.0, byCar.body().path("amountToPay").asDouble());
        assertTrue(byCar.body().path("arrivalByCar").asBoolean());
    }

    @Test
    void aSponsoredEventIsConfirmedWithoutPayment() {
        long id = event(EventPaymentMode.COMPANY_SPONSORED, 5, LocalDateTime.now().plusDays(3), false);
        Response reservation = reserve(user, id, null, false);
        assertEquals("CONFIRMED", reservation.body().path("status").asString());
        assertEquals(0.0, reservation.body().path("amountToPay").asDouble());
        assertEquals(409, call("POST", "/api/payments/checkout/init?reservationId=" + reservation.body().path("id").asLong(), user, null).status());
    }

    @Test
    void fullAndPastEventsAreClosed() {
        long full = event(EventPaymentMode.COMPANY_SPONSORED, 1, LocalDateTime.now().plusDays(3), false);
        assertEquals(200, reserve(newUser(), full, null, false).status());
        assertProblem(409, "EVENT_FULL", reserve(user, full, null, false));

        long past = event(EventPaymentMode.COMPANY_SPONSORED, 5, LocalDateTime.now().minusDays(1), false);
        assertProblem(409, "EVENT_PAST", reserve(user, past, null, false));
    }

    @Test
    void cancellingGivesThePlaceBack() {
        long id = event(EventPaymentMode.COMPANY_SPONSORED, 1, LocalDateTime.now().plusDays(3), false);
        long reservation = reserve(user, id, null, false).body().path("id").asLong();
        assertEquals("CONFIRMED", mine(reservation).path("status").asString());
        assertTrue(mine(reservation).path("freeCancellation").asBoolean());

        Response cancelled = call("POST", "/api/reservations/" + reservation + "/cancel", user, null);
        assertEquals("CANCELLED", cancelled.body().path("status").asString());
        assertEquals(0.0, cancelled.body().path("refundedAmount").asDouble());
        assertEquals(0.0, cancelled.body().path("pendingRefundAmount").asDouble());
        assertProblem(409, "NOT_CANCELLABLE", call("POST", "/api/reservations/" + reservation + "/cancel", user, null));
        assertEquals(200, reserve(newUser(), id, null, false).status());
        assertEquals(200, reserve(newUser(), event(EventPaymentMode.COMPANY_SPONSORED, 1, LocalDateTime.now().plusHours(5), false), null, false).status());
    }

    @Test
    void lessThanADayBeforeThereIsNoFreeCancellation() {
        long id = event(EventPaymentMode.COMPANY_SPONSORED, 5, LocalDateTime.now().plusHours(10), false);
        long reservation = reserve(user, id, null, false).body().path("id").asLong();
        assertFalse(mine(reservation).path("freeCancellation").asBoolean());
    }

    @Test
    void anUnpaidPlaceIsFreeAgainAfterThirtyMinutes() throws Exception {
        long id = paidEvent(1, 5);
        long reservation = reserve(user, id, packageId(id, 0), false).body().path("id").asLong();
        LocalDateTime payUntil = LocalDateTime.parse(mine(reservation).path("payUntil").asString());
        long minutes = java.time.Duration.between(LocalDateTime.now(), payUntil).toMinutes();
        assertTrue(minutes >= 28 && minutes <= 30, "kalan süre: " + minutes);
        String other = newUser();
        assertProblem(409, "EVENT_FULL", reserve(other, id, packageId(id, 0), false));

        makeOlder(reservation, 29);
        Thread.sleep(1_500); // zamanlanmış iş en az bir kez çalışsın
        assertEquals("AWAITING_PAYMENT", mine(reservation).path("status").asString());

        makeOlder(reservation, 31);
        for (int i = 0; i < 40 && !"EXPIRED".equals(mine(reservation).path("status").asString()); i++) {
            Thread.sleep(250);
        }
        assertEquals("EXPIRED", mine(reservation).path("status").asString());
        assertTrue(mine(reservation).path("payUntil").isNull());
        assertEquals(1, call("GET", "/api/events/" + id, user, null).body().path("remainingCapacity").asInt());
        assertProblem(409, "RESERVATION_EXPIRED", call("POST", "/api/payments/checkout/init?reservationId=" + reservation, user, null));
        assertEquals(200, reserve(other, id, packageId(id, 0), false).status());
    }

    @Test
    void aConfirmedPlaceNeverExpires() throws Exception {
        long id = event(EventPaymentMode.COMPANY_SPONSORED, 1, LocalDateTime.now().plusDays(3), false);
        long reservation = reserve(user, id, null, false).body().path("id").asLong();
        makeOlder(reservation, 600);
        Thread.sleep(1_500);
        assertEquals("CONFIRMED", mine(reservation).path("status").asString());
    }

    // --- ödeme başlatma ve abonelik planları

    @Test
    void thePaymentPageBelongsToTheOwnerOfTheReservation() {
        long id = paidEvent(5, 5);
        long reservation = reserve(user, id, packageId(id, 0), false).body().path("id").asLong();
        String path = "/api/payments/checkout/init?reservationId=" + reservation;
        assertEquals(403, call("POST", path, newUser(), null).status());

        Response first = call("POST", path, user, null);
        assertEquals("REQUIRES_ACTION", first.body().path("status").asString());
        String page = first.body().path("paymentPageUrl").asString();
        assertFalse(page.isBlank());
        assertFalse(first.raw().contains("conversationId"), "iç eşleştirme anahtarı dışarı verilmez");
        assertEquals(page, call("POST", path, user, null).body().path("paymentPageUrl").asString(), "aynı ödeme sürer");
        assertEquals(404, call("POST", "/api/payments/checkout/init?reservationId=999999999", user, null).status());
    }

    @Test
    void thePlansAreListedFromTheCheapest() {
        JsonNode plans = call("GET", "/api/subscriptions/plans", user, null).body();
        assertEquals(2, plans.size());
        assertEquals("WEEKLY", plans.get(0).path("intervalType").asString());
        assertEquals(149.99, plans.get(0).path("price").asDouble());
        assertEquals("MONTHLY", plans.get(1).path("intervalType").asString());
        assertEquals(404, call("POST", "/api/subscriptions/checkout/init", user, Map.of("planId", 999999999)).status());
        assertEquals(400, call("POST", "/api/subscriptions/checkout/init", user, Map.of()).status());
    }

    // --- yardımcılar

    private void makeOlder(long reservationId, int minutes) {
        sql.update("update reservations set created_at = ? where id = ?", java.sql.Timestamp.valueOf(LocalDateTime.now().minusMinutes(minutes)), reservationId);
    }

    private long paidEvent(int capacity, int daysAhead) {
        return event(EventPaymentMode.USER_PAID, capacity, LocalDateTime.now().plusDays(daysAhead), true);
    }

    private long event(EventPaymentMode mode, int capacity, LocalDateTime date, boolean withPackages) {
        Event event = new Event();
        event.setTitle("Ucretli etkinlik");
        event.setEventDate(date);
        event.setCapacity(capacity);
        event.setPrepaidAmount(BigDecimal.ZERO);
        event.setContext(ContextType.INDIVIDUAL);
        event.setVisibility(EventVisibility.PUBLIC);
        event.setPaymentMode(mode);
        event.setType(EventType.CONCERT);
        if (withPackages) {
            addPackage(event, "Standart", "100.00", 0);
            addPackage(event, "Premium", "180.00", 1);
        }
        return events.save(event).getId();
    }

    private static void addPackage(Event event, String name, String price, int order) {
        EventPackage option = new EventPackage();
        option.setEvent(event);
        option.setName(name);
        option.setPrice(new BigDecimal(price));
        option.setSortOrder(order);
        event.getPackages().add(option);
    }

    private long packageId(long eventId, int index) {
        return call("GET", "/api/events/" + eventId, user, null).body().path("packages").get(index).path("id").asLong();
    }

    private Response reserve(String token, long eventId, Long packageId, boolean byCar) {
        return call("POST", "/api/reservations/events/" + eventId + "?byCar=" + byCar
                + (packageId == null ? "" : "&packageId=" + packageId), token, null);
    }

    private JsonNode mine(long reservationId) {
        for (JsonNode reservation : call("GET", "/api/reservations", user, null).body()) {
            if (reservation.path("id").asLong() == reservationId) {
                return reservation;
            }
        }
        throw new AssertionError("rezervasyon listede yok");
    }

    private boolean listed(String context, String token, long eventId) {
        for (JsonNode event : call("GET", "/api/events?context=" + context, token, null).body()) {
            if (event.path("id").asLong() == eventId) {
                return true;
            }
        }
        return false;
    }

    private String admin() {
        String email = registerFreshUser();
        User admin = users.findByEmail(email).orElseThrow();
        admin.setRole("ADMIN");
        users.save(admin);
        return loginToken(email, "Test-Password-123");
    }

    private String newUser() {
        return loginToken(registerFreshUser(), "Test-Password-123");
    }

    private Response call(String method, String path, String token, Object body) {
        return send(method, path, token, body, Map.of());
    }

    private static void assertProblem(int status, String code, Response response) {
        assertEquals(List.of(status, code), List.of(response.status(), String.valueOf(response.code())), response.raw());
    }
}
