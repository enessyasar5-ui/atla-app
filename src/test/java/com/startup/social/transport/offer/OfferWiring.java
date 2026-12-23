package com.startup.social.transport.offer;

import com.startup.social.transport.pairing.Pairing;
import com.startup.social.config.FeatureFlags;
import com.startup.social.event.Events;
import com.startup.social.repository.RouteOfferRepository;
import com.startup.social.transport.waiting.WaitingPassengers;
import com.startup.social.transport.road.BusStopIndex;
import com.startup.social.transport.road.RoadRules;
import com.startup.social.transport.road.RouteGeometryService;
import com.startup.social.transport.shared.People;
import com.startup.social.transport.stop.Stops;
import tools.jackson.databind.ObjectMapper;

/** Birim testleri için: modülü Spring olmadan kurar. */
public final class OfferWiring {

    private OfferWiring() {
    }

    public static RouteOffers offers(RouteOfferRepository routes, Events events, RouteGeometryService geometry,
                                     RouteBookings bookings, RouteTrips trips, Stops stops, People people,
                                     WaitingPassengers intents, Pairing pairing, FeatureFlags features, RoadRules roadRules, BusStopIndex busStops, ObjectMapper json) {
        RouteCandidates candidates = new RouteCandidates(geometry, stops);
        RoutePath path = new RoutePath(routes, geometry, candidates, bookings, people, roadRules, json);
        RouteViews views = new RouteViews(path, people, busStops);
        return new RouteOfferService(routes, events, path, views, candidates, geometry, bookings, trips, stops, people, intents, pairing,
                features, new RouteResponses(path, views, people));
    }
}
