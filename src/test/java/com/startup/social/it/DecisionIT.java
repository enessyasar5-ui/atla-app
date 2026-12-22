package com.startup.social.it;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Yönetici karar verince: ilgili kişi haber alır, kararın kim tarafından verildiği kaydedilir. */
class DecisionIT extends TransportScenario {

    private static final String ADMIN = "yonetici@ornek-sirket.example";

    @Test
    void theDriverHearsTheDecisionAndItIsRecorded() {
        String applicant = loginToken(registerFreshUser(), USER_PASSWORD);
        assertEquals(0, notices(applicant).size());
        long id = apply(applicant);

        decide(id, "REJECTED");
        assertEquals(List.of("DRIVER_REJECTED"), kinds(applicant));
        apply(applicant);
        JsonNode waiting = waiting(id);
        assertTrue(waiting.path("reviewReason").asString().contains("REJECTED"), "yönetici eski kararı görür: " + waiting);
        Response mine = send("GET", "/api/drivers/me", applicant, null, Map.of());
        assertFalse(mine.raw().contains("reviewReason"), "inceleme nedeni sürücüye gösterilmez");

        decide(id, "APPROVED");
        assertEquals(List.of("DRIVER_APPROVED", "DRIVER_REJECTED"), kinds(applicant));
        assertFalse(notices(applicant).get(0).path("read").asBoolean());
        assertEquals(204, send("POST", "/api/notices/read", applicant, null, Map.of()).status());
        assertTrue(notices(applicant).get(0).path("read").asBoolean());

        List<String> outcomes = new ArrayList<>();
        for (JsonNode decision : get("/api/admin/decisions", ADMIN).body()) {
            if ("DRIVER_STATUS".equals(decision.path("action").asString()) && decision.path("targetId").asLong() == id) {
                assertEquals("Demo Yonetici", decision.path("adminName").asString());
                outcomes.add(decision.path("outcome").asString());
            }
        }
        assertEquals(List.of("APPROVED", "REJECTED"), outcomes);
    }

    @Test
    void onlyThePersonWhoComplainedGetsAMessage() {
        Driver driver = driverWithActiveTrip(1);
        String passenger = subscribedPassenger();
        long rideId = approvedRide(driver, passenger);
        Response report = send("POST", "/api/reports", passenger, Map.of("reportedUserId", driver.userId(), "rideRequestId", rideId,
                "category", "RUDE", "description", "Kaba davrandı"), Map.of());
        assertEquals(200, report.status(), report.raw());

        assertEquals(200, patch("/api/admin/reports/" + report.body().path("id").asLong(), ADMIN,
                Map.of("status", "CLOSED", "adminNote", "Konuşuldu")).status());

        assertEquals(List.of("REPORT_CLOSED"), kinds(passenger));
        assertEquals(List.of(), kinds(driver.token()), "şikâyet edilen kişi haber almaz");
        assertFalse(send("GET", "/api/notices", passenger, null, Map.of()).raw().contains("Konuşuldu"), "yönetici notu dışarı çıkmaz");
    }

    @Test
    void stopObjectionsAndCompanyChangesAreAnswered() {
        String user = loginToken(registerFreshUser(), USER_PASSWORD);
        long objection = send("POST", "/api/stop-objections", user, Map.of("latitude", 37.9, "longitude", 26.5), Map.of()).body().path("id").asLong();
        assertEquals(200, patch("/api/admin/stop-objections/" + objection, ADMIN, Map.of("status", "REJECTED")).status());

        long company = post("/api/admin/companies", ADMIN, Map.of("name", "Karar " + UUID.randomUUID())).body().path("id").asLong();
        String code = post("/api/admin/companies/" + company + "/invites", ADMIN, Map.of("maxUses", 1)).body().path("code").asString();
        assertEquals(200, send("POST", "/api/company/join", user, Map.of("code", code), Map.of()).status());
        long userId = send("GET", "/api/me", user, null, Map.of()).body().path("id").asLong();
        assertEquals(204, delete("/api/admin/companies/" + company + "/members/" + userId, ADMIN).status());

        assertEquals(List.of("COMPANY_LEFT", "STOP_STAYS_CLOSED"), kinds(user));
        String decisions = get("/api/admin/decisions", ADMIN).raw();
        for (String action : List.of("COMPANY_CREATED", "INVITE_CREATED", "MEMBER_REMOVED", "STOP_OBJECTION")) {
            assertTrue(decisions.contains(action), action);
        }
        assertFalse(decisions.contains(code), "davet kodu kayda yazılmaz");
    }

    @Test
    void aBadRatingTellsTheAdminWhyTheDriverWaits() {
        Driver driver = driverWithActiveTrip(4);
        for (int i = 0; i < 3; i++) {
            String passenger = subscribedPassenger();
            long rideId = approvedRide(driver, passenger);
            assertEquals(200, send("POST", "/api/reports", passenger, Map.of("reportedUserId", driver.userId(), "rideRequestId", rideId,
                    "category", "UNSAFE_DRIVING"), Map.of()).status());
        }
        long profileId = driverProfiles.findByUserId(driver.userId()).orElseThrow().getId();
        assertTrue(waiting(profileId).path("reviewReason").asString().contains("3 açık şikâyet"), waiting(profileId).toString());
    }

    private long apply(String token) {
        Response applied = send("POST", "/api/drivers/applications", token, Map.of("licenseNumber", "EHL-2",
                "plateNumber", "35 D " + UUID.randomUUID().toString().substring(0, 6), "seatCount", 3, "vehicleType", "Sedan",
                "insurancePolicyNumber", "POL-2"), Map.of());
        assertEquals(200, applied.status(), applied.raw());
        return applied.body().path("id").asLong();
    }

    private void decide(long id, String status) {
        assertEquals(200, patch("/api/drivers/applications/" + id + "/status?status=" + status, ADMIN, null).status());
    }

    private JsonNode waiting(long id) {
        for (JsonNode application : get("/api/admin/driver-applications", ADMIN).body()) {
            if (application.path("id").asLong() == id) {
                return application;
            }
        }
        throw new AssertionError("başvuru listede yok: " + id);
    }

    private JsonNode notices(String token) {
        return send("GET", "/api/notices", token, null, Map.of()).body();
    }

    private List<String> kinds(String token) {
        List<String> kinds = new ArrayList<>();
        notices(token).forEach(notice -> kinds.add(notice.path("kind").asString()));
        return kinds;
    }
}
