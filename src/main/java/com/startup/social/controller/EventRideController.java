package com.startup.social.controller;

import com.startup.social.transport.offer.EventRide;
import com.startup.social.transport.offer.RouteOffers;
import com.startup.social.account.Accounts;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Etkinliğe birlikte git (özellik: event-rides): bu etkinliğe giden sürüşler. */
@RestController
public class EventRideController {

    private final RouteOffers routeOffers;
    private final Accounts accounts;

    public EventRideController(RouteOffers routeOffers, Accounts accounts) {
        this.routeOffers = routeOffers;
        this.accounts = accounts;
    }

    @GetMapping("/api/events/{id}/rides")
    public ResponseEntity<List<EventRide>> rides(@PathVariable Long id) {
        return ResponseEntity.ok(routeOffers.toEvent(accounts.current(), id));
    }
}
