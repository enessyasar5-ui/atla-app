package com.startup.social.transport.match;

import com.startup.social.transport.pairing.Pairing;
import com.startup.social.config.FeatureFlags;
import com.startup.social.feature.hazard.StopHazards;
import com.startup.social.transport.objection.StopObjections;
import com.startup.social.transport.offer.RouteBookings;
import com.startup.social.transport.offer.RouteOffers;
import com.startup.social.transport.road.NightRule;
import com.startup.social.transport.road.BusStopIndex;
import com.startup.social.transport.road.RoadSnapService;
import com.startup.social.transport.road.WalkingDistanceService;
import com.startup.social.transport.shared.People;
import com.startup.social.transport.stop.Stops;
import com.startup.social.transport.trip.Trips;
import com.startup.social.transport.waiting.WaitingPassengers;
import org.springframework.messaging.simp.SimpMessagingTemplate;

/** Birim testleri için: modülü Spring olmadan kurar. */
public final class MatchWiring {

    private MatchWiring() {
    }

    public static Matches matches(RouteOffers routes, RouteBookings bookings, Trips trips, Stops stops, People people,
                                  RoadSnapService roads, BusStopIndex busStops, WalkingDistanceService walking,
                                  StopHazards hazards, SimpMessagingTemplate messages,
                                  StopObjections objections, WaitingPassengers waiting, Pairing pairing, NightRule night, FeatureFlags features) {
        StopRules rules = new StopRules(routes, hazards, objections, night, features);
        RouteFinder finder = new RouteFinder(routes, bookings, busStops, walking, rules);
        NearbyDrivers nearby = new NearbyDrivers(routes, trips, people, pairing, waiting, messages);
        return new MatchService(routes, trips, stops, people, roads, pairing, night, features, rules, finder, nearby);
    }
}
