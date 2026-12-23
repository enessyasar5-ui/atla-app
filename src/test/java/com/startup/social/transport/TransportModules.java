package com.startup.social.transport;

import com.startup.social.transport.pairing.Pairing;
import com.startup.social.account.Accounts;
import com.startup.social.config.FeatureFlags;
import com.startup.social.event.EventWiring;
import com.startup.social.feature.hazard.StopHazardService;
import com.startup.social.feature.push.PushService;
import com.startup.social.feature.referral.ReferralService;
import com.startup.social.repository.CompanyMembershipRepository;
import com.startup.social.repository.DriverProfileRepository;
import com.startup.social.repository.EventRepository;
import com.startup.social.repository.RideRequestRepository;
import com.startup.social.repository.RouteOfferRepository;
import com.startup.social.repository.StopSuggestionRepository;
import com.startup.social.repository.SubscriptionRepository;
import com.startup.social.repository.TripSessionRepository;
import com.startup.social.repository.VirtualStopRepository;
import com.startup.social.driver.DriverPoints;
import com.startup.social.driver.DriverWiring;
import com.startup.social.transport.waiting.WaitingPassengers;
import com.startup.social.subscription.SubscriptionWiring;
import com.startup.social.transport.match.MatchWiring;
import com.startup.social.transport.match.Matches;
import com.startup.social.transport.objection.StopObjections;
import com.startup.social.transport.offer.OfferWiring;
import com.startup.social.transport.offer.RouteBookings;
import com.startup.social.transport.offer.RouteOffers;
import com.startup.social.transport.offer.RouteTrips;
import com.startup.social.transport.request.RequestWiring;
import com.startup.social.transport.request.RideRequests;
import com.startup.social.transport.road.NightRule;
import com.startup.social.transport.road.BusStopIndex;
import com.startup.social.transport.road.RoadRules;
import com.startup.social.transport.road.RoadSnapService;
import com.startup.social.transport.road.RouteGeometryService;
import com.startup.social.transport.road.WalkingDistanceService;
import com.startup.social.transport.shared.People;
import com.startup.social.transport.stop.StopWiring;
import com.startup.social.transport.stop.Stops;
import com.startup.social.transport.trip.TripWiring;
import com.startup.social.transport.trip.Trips;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import tools.jackson.databind.ObjectMapper;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Collection;
import java.util.stream.Collectors;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;

/**
 * Beş ulaşım modülünü gerçek hâlleriyle birbirine bağlar; yalnızca veritabanı ve dış servisler sahtedir.
 * Bölünmeden önceki TransportService birim testleri bununla, içerikleri değişmeden çalışır.
 */
class TransportModules {

    private static final NightRule NOON = new NightRule(Clock.fixed(Instant.parse("2026-12-23T09:00:00Z"), ZoneId.of("Europe/Istanbul")),
            new FeatureFlags(), "22:00", "06:00");

    final Stops stops;
    final RouteOffers offers;
    final Trips trips;
    final Matches matches;
    final RideRequests requests;

    TransportModules(VirtualStopRepository virtualStops, StopSuggestionRepository suggestions, RouteOfferRepository routes,
                     RideRequestRepository rideRequests, DriverProfileRepository driverProfiles, CompanyMembershipRepository memberships,
                     EventRepository events, SubscriptionRepository subscriptions, TripSessionRepository tripSessions,
                     DriverPoints points, RouteGeometryService geometry, RoadSnapService roads, ObjectMapper json,
                     WaitingPassengers intents) {
        FeatureFlags features = mock(FeatureFlags.class);
        lenient().when(features.isEnabled(anyString())).thenReturn(true);
        Pairing pairing = mock(Pairing.class);
        lenient().when(pairing.between(any(), any())).thenReturn(Pairing.Fit.OK);
        lenient().when(pairing.withDrivers(any(), any())).thenAnswer(call -> call.<Collection<Long>>getArgument(1).stream()
                .collect(Collectors.toMap(id -> id, id -> Pairing.Fit.OK)));
        People people = new People(memberships, DriverWiring.drivers(driverProfiles));
        RouteBookings bookings = RequestWiring.bookings(rideRequests, points, mock(ReferralService.class));
        RouteTrips routeTrips = TripWiring.routeTrips(tripSessions);
        stops = StopWiring.stops(virtualStops, suggestions, people);
        offers = OfferWiring.offers(routes, EventWiring.events(events), geometry, bookings, routeTrips, stops, people, intents, pairing, features, mock(RoadRules.class), mock(BusStopIndex.class), json);
        trips = TripWiring.trips(tripSessions, routeTrips, offers, bookings, people, intents);
        matches = MatchWiring.matches(offers, bookings, trips, stops, people, roads, mock(BusStopIndex.class),
                mock(WalkingDistanceService.class), mock(StopHazardService.class), mock(SimpMessagingTemplate.class),
                mock(StopObjections.class), intents, pairing, NOON, features);
        requests = RequestWiring.requests(rideRequests, SubscriptionWiring.subscriptions(subscriptions), offers, bookings, trips, matches, stops, people,
                points, mock(ReferralService.class), mock(PushService.class), features, intents, mock(Accounts.class), pairing);
    }
}
