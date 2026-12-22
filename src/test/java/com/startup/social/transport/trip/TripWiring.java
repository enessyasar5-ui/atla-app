package com.startup.social.transport.trip;

import com.startup.social.repository.TripSessionRepository;
import com.startup.social.service.PassengerIntentService;
import com.startup.social.transport.offer.RouteBookings;
import com.startup.social.transport.offer.RouteOffers;
import com.startup.social.transport.offer.RouteTrips;
import com.startup.social.transport.shared.People;

/** Birim testleri için: modülü Spring olmadan kurar. */
public final class TripWiring {

    private TripWiring() {
    }

    public static RouteTrips routeTrips(TripSessionRepository trips) {
        return new ActiveTrips(trips);
    }

    public static Trips trips(TripSessionRepository trips, RouteTrips routeTrips, RouteOffers routes, RouteBookings bookings,
                              People people, PassengerIntentService intents) {
        return new TripService(trips, routeTrips, routes, bookings, people, intents);
    }
}
