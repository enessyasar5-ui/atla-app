package com.startup.social.it;

import com.startup.social.entity.User;
import com.startup.social.privacy.Privacy;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Kayıt, giriş, profil ve hesap silmenin sözleşmesi, dışarıdan (HTTP) bakışla. */
class AccountIT extends TransportScenario {

    @Autowired
    private Privacy privacy;
    @Autowired
    private JdbcTemplate sql;

    // --- kayıt ve giriş

    @Test
    void aNewUserStartsAloneAndWithoutRights() {
        JsonNode me = call("GET", "/api/me", newUser(), null).body();
        assertEquals("USER", me.path("role").asString());
        assertEquals("INDIVIDUAL", me.path("activeContext").asString());
        assertEquals("NOT_APPLIED", me.path("driverStatus").asString());
        assertEquals("INACTIVE", me.path("subscriptionStatus").asString());
        assertEquals(0, me.path("bonusPoints").asInt());
        assertTrue(me.path("companyId").isNull());
    }

    @Test
    void theSameEmailCannotRegisterTwiceInAnySpelling() {
        String email = email();
        assertEquals(200, register(email.toUpperCase(), USER_PASSWORD, null).status());
        assertEquals(email, call("GET", "/api/me", loginToken(email, USER_PASSWORD), null).body().path("email").asString());
        assertProblem(409, "EMAIL_IN_USE", register(email, USER_PASSWORD, null));
    }

    @Test
    void oneOfManyRegistrationsAtTheSameMomentWins() {
        String email = email();
        List<Integer> results = atOnce(8, () -> register(email, USER_PASSWORD, null).status());
        assertEquals(1, results.stream().filter(status -> status == 200).count(), results.toString());
        assertEquals(7, results.stream().filter(status -> status == 409).count(), results.toString());
    }

    @Test
    void aPasswordThatIsTooLongGetsAClearAnswer() {
        // bcrypt en fazla 72 bayt okur; Türkçe harfler 2 bayttır
        assertEquals(200, register(email(), "a1".repeat(36), null).status());
        assertProblem(400, "PASSWORD_TOO_LONG", register(email(), "a1".repeat(36) + "x", null));
        assertProblem(400, "PASSWORD_TOO_LONG", register(email(), "ş".repeat(40), null));

        String user = registerFreshUser();
        assertEquals(401, login(user, "a1".repeat(50)).status());
    }

    @Test
    void parallelGuessesDoNotGetAroundTheLimit() {
        String email = registerFreshUser();
        // Ayrı bir istemci adresi: IP başına sayaç dolunca diğer testler etkilenmesin
        List<Integer> results = atOnce(40, () -> send("POST", "/api/auth/login", null,
                Map.of("email", email, "password", "yanlis-parola"), Map.of("X-Forwarded-For", "203.0.113.9")).status());
        long checked = results.stream().filter(status -> status == 401).count();
        assertTrue(checked <= 10, checked + " parola denendi, sınır 10");
        assertEquals(40 - checked, results.stream().filter(status -> status == 429).count(), results.toString());
    }

    @Test
    void theInviterIsRememberedAndAWrongCodeDoesNotStopTheRegistration() {
        String inviter = newUser();
        String code = call("GET", "/api/referrals/me", inviter, null).body().path("code").asString();
        assertEquals(200, register(email(), USER_PASSWORD, code.toLowerCase()).status());
        assertEquals(200, register(email(), USER_PASSWORD, "YOKBOYLE").status());
        assertEquals(1, call("GET", "/api/referrals/me", inviter, null).body().path("invitedCount").asInt());
    }

    // --- profil

    @Test
    void companyModeNeedsACompany() {
        String user = newUser();
        assertProblem(403, "COMPANY_MEMBERSHIP_REQUIRED", call("PATCH", "/api/me/context", user, Map.of("activeContext", "COMPANY")));
        assertEquals(400, call("PATCH", "/api/me/context", user, Map.of("activeContext", "TAKSI")).status());
        assertEquals("INDIVIDUAL", call("PATCH", "/api/me/context", user, Map.of("activeContext", "INDIVIDUAL")).body().path("activeContext").asString());
    }

    @Test
    void homeAndWorkAreSavedOneByOne() {
        String user = newUser();
        assertEquals(200, call("PATCH", "/api/me/commute-locations", user,
                Map.of("homeAddress", "  Ev adresi ", "homeLatitude", 38.47, "homeLongitude", 27.11)).status());
        Response work = call("PATCH", "/api/me/commute-locations", user, Map.of("workLatitude", 38.45, "workLongitude", 27.20));
        assertEquals("Ev adresi", work.body().path("homeAddress").asString());
        assertEquals(38.47, work.body().path("homeLatitude").asDouble());
        assertFalse(work.body().path("homeSnappedLatitude").isNull());
        assertEquals("Is", work.body().path("workAddress").asString());

        assertEquals(400, call("PATCH", "/api/me/commute-locations", user, Map.of("homeLatitude", 138.0, "homeLongitude", 27.0)).status());
        assertEquals(400, call("PATCH", "/api/me/commute-locations", user,
                Map.of("homeAddress", "x".repeat(300), "homeLatitude", 38.47, "homeLongitude", 27.11)).status());
    }

    // --- verim ve hesabım

    @Test
    void theDownloadHasEverythingTheAppKnowsAboutMe() {
        Person person = personWithDataEverywhere();
        String data = call("GET", "/api/privacy/export", person.token(), null).raw();
        for (String expected : person.texts()) {
            assertTrue(data.contains(expected), "indirilen veride yok: " + expected);
        }
        assertTrue(data.contains(String.valueOf(person.latitude())), "konumlar da kişinin verisidir");
        assertFalse(data.contains("$2a$"));
    }

    @Test
    void aDeletionCanBeTakenBack() {
        Person person = personWithDataEverywhere();
        assertFalse(call("POST", "/api/privacy/deletion", person.token(), null).body().path("deletionScheduledFor").isNull());
        privacy.nightlyCleanup();
        assertEquals(200, call("GET", "/api/me", person.token(), null).status(), "30 gün dolmadan silinmemeli");
        assertTrue(call("DELETE", "/api/privacy/deletion", person.token(), null).body().path("deletionScheduledFor").isNull());
    }

    @Test
    void afterTheDeletionNothingAboutThePersonIsLeft() {
        Person person = personWithDataEverywhere();
        Person other = personWithDataEverywhere();
        User user = users.findByEmail(person.email()).orElseThrow();
        assertFalse(whereIs(person).isEmpty(), "test verisi gerçekten yazılmış olmalı");

        call("POST", "/api/privacy/deletion", person.token(), null);
        sql.update("update users set deletion_requested_at = ? where id = ?", LocalDateTime.now().minusDays(31), user.getId());
        privacy.nightlyCleanup();

        assertEquals(List.of(), whereIs(person), "silinen kişinin verisi bu sütunlarda kaldı");
        assertEquals(0, sql.queryForObject("select count(*) from push_subscriptions where user_id = ?", Integer.class, user.getId()));
        assertEquals(0, sql.queryForObject("select count(*) from user_blocks where ? in (blocker_id, blocked_id)", Integer.class, user.getId()));
        assertEquals(401, call("GET", "/api/me", person.token(), null).status());
        assertEquals(401, login(person.email(), USER_PASSWORD).status());
        assertEquals("SUSPENDED", sql.queryForObject("select status from driver_profiles where user_id = ?", String.class, user.getId()));

        assertEquals(200, call("GET", "/api/me", other.token(), null).status());
        assertFalse(whereIs(other).isEmpty(), "başkasının verisine dokunulmamalı");
        assertEquals(200, register(person.email(), USER_PASSWORD, null).status(), "aynı e-posta yeniden kayıt olabilir");
    }

    /** Yöneticinin açtığı yer başkalarına da açıktır: yer kalır, kişinin yazdığı not silinir. */
    @Test
    void aPlaceOpenedByAnAdminStaysAfterTheDeletionButNotTheWordsOfThePerson() {
        Person person = personWithDataEverywhere();
        User user = users.findByEmail(person.email()).orElseThrow();
        sql.update("update stop_objections set status = 'APPROVED' where user_id = ?", user.getId());
        call("POST", "/api/privacy/deletion", person.token(), null);
        sql.update("update users set deletion_requested_at = ? where id = ?", LocalDateTime.now().minusDays(31), user.getId());
        privacy.nightlyCleanup();
        assertEquals(1, sql.queryForObject("select count(*) from stop_objections where user_id = ? and note is null", Integer.class, user.getId()));
        sql.update("delete from stop_objections where user_id = ?", user.getId()); // test veritabanı ortak: yer yeniden kapansın
    }

    @Test
    void nobodySeesWhereADriverLivesInTheListOfStops() {
        Person person = personWithDataEverywhere();
        assertTrue(call("GET", "/api/stops?context=INDIVIDUAL", person.token(), null).raw().contains("Kapim"), "kişi kendi noktasını görür");
        String stranger = newUser();
        String stops = call("GET", "/api/stops?context=INDIVIDUAL", stranger, null).raw();
        assertFalse(stops.contains(String.valueOf(person.latitude())), "başkasının evi durak listesinde");
        assertTrue(stops.contains("Menemen Gar"), "ortak duraklar görünmeye devam eder");

        // Kimliği tahmin ederek de alınamaz
        long home = sql.queryForObject("select max(id) from virtual_stops where name like ?", Long.class, "Kapim%");
        sql.update("insert into driver_profiles (company_only, managed_by_company, point_value_in_try, reward_point_balance, reward_points_per_passenger, "
                + "reward_program_enabled, total_reward_points_earned, total_reward_points_spent, user_id, license_number, status) "
                + "values (0, 0, 1, 0, 0, 0, 0, 0, ?, 'X', 'APPROVED')", call("GET", "/api/me", stranger, null).body().path("id").asLong());
        assertEquals(404, call("POST", "/api/routes", stranger, Map.of("context", "INDIVIDUAL", "availableSeats", 1,
                "originStopId", home, "destinationLatitude", 38.43, "destinationLongitude", 27.15)).status());
    }

    // --- yardımcılar

    /** Verisi uygulamanın her yerinde olan biri: her metin ve konum yalnızca ona ait, veritabanında aranabilir. */
    private record Person(String email, String token, List<String> texts, double latitude) {
    }

    private Person personWithDataEverywhere() {
        String mark = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        double latitude = 38.4 + (UUID.randomUUID().getMostSignificantBits() & 0xFFFFFFL) / 1e9;
        Driver driver = driverWithActiveTrip(1);
        String passenger = registerFreshUser();
        subscribe(users.findByEmail(passenger).orElseThrow());
        String token = loginToken(passenger, USER_PASSWORD);

        ok(call("POST", "/api/drivers/applications", token, Map.of("licenseNumber", "EHL-" + mark, "plateNumber", "35 " + mark,
                "seatCount", 3, "vehicleType", "Sedan", "brandModel", "Egea", "color", "Gri", "insurancePolicyNumber", "POL-" + mark)));
        Map<String, Object> commute = Map.of("homeAddress", "Ev " + mark, "homeLatitude", latitude, "homeLongitude", 27.11,
                "workAddress", "Is " + mark, "workLatitude", latitude, "workLongitude", 27.12);
        ok(call("PATCH", "/api/drivers/me/commute-locations", token, commute));
        ok(call("PATCH", "/api/me/commute-locations", token, commute));
        ok(call("PUT", "/api/safety/emergency-contact", token, Map.of("name", "Yakin " + mark, "phone", "05551112233")));
        ok(call("POST", "/api/intents", token, Map.of("context", "INDIVIDUAL", "pickupLatitude", latitude, "pickupLongitude", 27.11,
                "dropoffLatitude", 38.45, "dropoffLongitude", 27.20)));
        ok(call("POST", "/api/push/subscriptions", token, Map.of("endpoint", "https://push.example/" + mark, "keys", Map.of("p256dh", "anahtar", "auth", "gizli"))));
        long ride = approvedRide(driver, token);
        ok(call("POST", "/api/stops/suggestions", token, Map.of("name", "Oneri " + mark, "latitude", latitude, "longitude", 27.11, "reason", "Yakin")));

        ok(call("POST", "/api/stop-objections", token, Map.of("latitude", latitude, "longitude", 27.11, "note", "Itiraz " + mark)));
        ok(call("POST", "/api/blocks", token, Map.of("rideRequestId", ride)));

        // Aynı kişi sürücü olarak da evinden yola çıkıyor
        sql.update("update driver_profiles set status = 'APPROVED' where user_id = ?", users.findByEmail(passenger).orElseThrow().getId());
        ok(call("POST", "/api/routes", token, Map.of("context", "INDIVIDUAL", "availableSeats", 2, "notes", "Not " + mark,
                "originLatitude", latitude, "originLongitude", 27.11, "originName", "Kapim " + mark,
                "destinationLatitude", 38.43, "destinationLongitude", 27.15, "destinationName", "Is")));
        sql.update("update ride_requests set requested_pickup_latitude = ?, requested_pickup_longitude = 27.11 where id = ?", latitude, ride);
        return new Person(passenger, token, List.of(passenger, "EHL-" + mark, "35 " + mark, "POL-" + mark, "Ev " + mark, "Is " + mark, "Yakin " + mark,
                "Kapim " + mark, "Oneri " + mark, "Not " + mark, "Itiraz " + mark), latitude);
    }

    /** Kişinin verisini tüm tabloların tüm metin ve konum sütunlarında arar; yeni tablo eklenince kendiliğinden kapsar. */
    private List<String> whereIs(Person person) {
        List<String> found = new ArrayList<>();
        sql.query("select table_name t, column_name c, data_type d from information_schema.columns where table_schema = database() "
                + "and data_type in ('varchar', 'longtext', 'text', 'double')", row -> {
            String table = row.getString("t");
            String column = row.getString("c");
            boolean text = !"double".equals(row.getString("d"));
            String from = "select count(*) from `" + table + "` where `" + column + "`";
            long count = text
                    ? person.texts().stream().mapToLong(value -> sql.queryForObject(from + " like ?", Long.class, "%" + value + "%")).sum()
                    : sql.queryForObject(from + " between ? and ?", Long.class, person.latitude() - 1e-9, person.latitude() + 1e-9);
            if (count > 0) {
                found.add(table + "." + column);
            }
        });
        return found;
    }

    private Response register(String email, String password, String inviteCode) {
        Map<String, Object> body = new HashMap<>(Map.of("fullName", "Test Kullanici", "phone", "05550001122", "email", email,
                "password", password, "acceptTerms", true));
        if (inviteCode != null) {
            body.put("inviteCode", inviteCode);
        }
        return call("POST", "/api/auth/register", null, body);
    }

    private Response login(String email, String password) {
        return call("POST", "/api/auth/login", null, Map.of("email", email, "password", password));
    }

    private static <T> List<T> atOnce(int count, Supplier<T> action) {
        try (ExecutorService pool = Executors.newFixedThreadPool(count)) {
            List<CompletableFuture<T>> running = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                running.add(CompletableFuture.supplyAsync(action, pool));
            }
            return running.stream().map(CompletableFuture::join).toList();
        }
    }

    private static String email() {
        return "it-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
    }

    private static void ok(Response response) {
        assertEquals(200, response.status() == 204 ? 200 : response.status(), response.raw());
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
