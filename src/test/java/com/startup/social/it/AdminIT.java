package com.startup.social.it;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Yönetim ekranının kullandığı uçlar: bekleyenler listelenir, karar verilince listeden düşer, başkası göremez. */
class AdminIT extends ApiIT {

    private static final String ADMIN = "yonetici@ornek-sirket.example";

    @Test
    void aDriverApplicationWaitsUntilTheAdminDecides() {
        String email = registerFreshUser();
        String applicant = loginToken(email, "Test-Password-123");
        String plate = "35 IT " + UUID.randomUUID().toString().substring(0, 5).toUpperCase();
        Response applied = send("POST", "/api/drivers/applications", applicant, Map.of("licenseNumber", "EHL-1", "plateNumber", plate,
                "seatCount", 3, "vehicleType", "Sedan", "brandModel", "Egea", "color", "Gri", "insurancePolicyNumber", "POL-1"), Map.of());
        assertEquals(200, applied.status(), applied.raw());

        JsonNode waiting = find("/api/admin/driver-applications", "plateNumber", plate);
        assertNotNull(waiting);
        assertEquals("Egea", waiting.path("brandModel").asString());
        assertFalse(waiting.toString().contains("@") || waiting.toString().contains("0555"), "e-posta ve telefon listede yok");

        long id = waiting.path("id").asLong();
        assertEquals(403, send("PATCH", "/api/drivers/applications/" + id + "/status?status=APPROVED", applicant, null, Map.of()).status(),
                "sürücü kendini onaylayamaz");
        assertEquals(200, patch("/api/drivers/applications/" + id + "/status?status=APPROVED", ADMIN, null).status());
        assertNull(find("/api/admin/driver-applications", "plateNumber", plate));
        assertEquals("APPROVED", send("GET", "/api/drivers/me", applicant, null, Map.of()).body().path("status").asString());
    }

    @Test
    void companiesAreListedByName() {
        String name = "AA " + UUID.randomUUID();
        assertEquals(200, post("/api/admin/companies", ADMIN, Map.of("name", name)).status());
        assertNotNull(find("/api/admin/companies", "name", name));
    }

    @Test
    void onlyTheAdminSeesTheLists() {
        for (String path : List.of("/api/admin/companies", "/api/admin/driver-applications", "/api/admin/stop-objections",
                "/api/admin/stop-hazards", "/api/admin/reports")) {
            assertEquals(200, get(path, ADMIN).status(), path);
            assertEquals(403, get(path, DEMO).status(), path);
            assertEquals(401, get(path, null).status(), path);
        }
    }

    private JsonNode find(String path, String field, String value) {
        for (JsonNode node : get(path, ADMIN).body()) {
            if (value.equals(node.path(field).asString())) {
                return node;
            }
        }
        return null;
    }
}
