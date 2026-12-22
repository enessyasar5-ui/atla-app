package com.startup.social.transport.offer;

import com.startup.social.config.FeatureFlags;
import com.startup.social.repository.EventRepository;
import com.startup.social.repository.RouteOfferRepository;
import com.startup.social.service.PassengerIntentService;
import com.startup.social.transport.road.RoadRules;
import com.startup.social.transport.road.RouteGeometryService;
import com.startup.social.transport.shared.People;
import com.startup.social.transport.stop.Stops;
import tools.jackson.databind.ObjectMapper;

/** Birim testleri için: modülü Spring olmadan kurar. */
public final class OfferWiring {

    private OfferWiring() {
    }

    public static RouteOffers offers(RouteOfferRepository routes, EventRepository events, RouteGeometryService geometry,
                                     RouteBookings bookings, RouteTrips trips, Stops stops, People people,
                                     PassengerIntentService intents, FeatureFlags features, RoadRules roadRules, ObjectMapper json) {
        RouteCandidates candidates = new RouteCandidates(geometry, stops);
        RoutePath path = new RoutePath(routes, geometry, candidates, bookings, people, roadRules, json);
        return new RouteOfferService(routes, events, path, candidates, geometry, bookings, trips, stops, people, intents, features);
    }
}
