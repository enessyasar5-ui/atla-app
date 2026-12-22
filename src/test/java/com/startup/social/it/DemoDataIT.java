package com.startup.social.it;

import com.startup.social.demo.DemoData;
import com.startup.social.repository.CompanyRepository;
import com.startup.social.repository.EventRepository;
import com.startup.social.repository.UserRepository;
import com.startup.social.repository.VirtualStopRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Demo verisi: testlerin ve e2e'nin dayandığı senaryo kurulur ve uygulama yeniden açılınca çoğalmaz. */
class DemoDataIT extends ApiIT {

    @Autowired
    private DemoData demoData;
    @Autowired
    private UserRepository users;
    @Autowired
    private CompanyRepository companies;
    @Autowired
    private EventRepository events;
    @Autowired
    private VirtualStopRepository stops;

    @Test
    void demoRideIsReady() {
        JsonNode ride = approvedRide();
        assertEquals("Bayrakli Ust Gecit", ride.path("originStopName").asString());
        assertEquals("Turkcell Merkez", ride.path("destinationStopName").asString());
        assertEquals("APPROVED", get("/api/me", DRIVER_800).body().path("driverStatus").asString());
        assertEquals("ACTIVE", get("/api/me", PASSENGER_BAYRAKLI).body().path("subscriptionStatus").asString());
        assertTrue(get("/api/events?context=COMPANY", DEMO).body().size() >= 8, "demo hesap şirket etkinliklerini görür");
    }

    @Test
    void startingAgainDoesNotCreateAnythingTwice() {
        // Paylaşılmış demo yolculuğu: eskiden bu durumda uygulama ikinci kez açılmıyordu
        long oldRide = approvedRide().path("id").asLong();
        assertEquals(200, post("/api/safety/share-links", PASSENGER_BAYRAKLI, java.util.Map.of("rideRequestId", oldRide)).status());

        List<Long> before = List.of(users.count(), companies.count(), events.count(), stops.count());

        demoData.run(null);

        List<Long> after = List.of(users.count(), companies.count(), events.count(), stops.count());
        assertEquals(before.subList(0, 3), after.subList(0, 3));
        assertTrue(after.get(3) <= before.get(3), "durak çoğalmamalı");
        assertTrue(approvedRide().path("id").asLong() != oldRide, "yeni demo yolculuğu başlamalı");
    }

    private JsonNode approvedRide() {
        List<JsonNode> approved = new java.util.ArrayList<>();
        get("/api/routes/requests", PASSENGER_BAYRAKLI).body().forEach(ride -> {
            if ("APPROVED".equals(ride.path("status").asString())) {
                approved.add(ride);
            }
        });
        assertEquals(1, approved.size(), approved.toString());
        return approved.get(0);
    }
}
