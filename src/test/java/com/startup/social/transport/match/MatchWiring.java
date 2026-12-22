package com.startup.social.transport.match;

import com.startup.social.transport.pairing.Pairing;
import com.startup.social.config.FeatureFlags;
import com.startup.social.feature.hazard.StopHazardService;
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
                                  StopHazardService hazards, SimpMessagingTemplate messages,
                                  StopObjections objections, WaitingPassengers waiting, Pairing pairing, NightRule night, FeatureFlags features) {
        return new MatchService(routes, bookings, trips, stops, people, roads, busStops, walking, hazards, messages, objections, waiting, pairing, night, features);
    }
}
