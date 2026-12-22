package com.startup.social.transport.request;

import com.startup.social.config.FeatureFlags;
import com.startup.social.feature.push.PushService;
import com.startup.social.feature.referral.ReferralService;
import com.startup.social.repository.RideRequestRepository;
import com.startup.social.repository.SubscriptionRepository;
import com.startup.social.repository.UserRepository;
import com.startup.social.service.DriverPointService;
import com.startup.social.service.PassengerIntentService;
import com.startup.social.transport.match.Matches;
import com.startup.social.transport.offer.RouteBookings;
import com.startup.social.transport.offer.RouteOffers;
import com.startup.social.transport.shared.People;
import com.startup.social.transport.stop.Stops;
import com.startup.social.transport.trip.Trips;

/** Birim testleri için: modülü Spring olmadan kurar. */
public final class RequestWiring {

    private RequestWiring() {
    }

    public static RouteBookings bookings(RideRequestRepository rideRequests, DriverPointService points, ReferralService referrals) {
        return new RideBookings(rideRequests, points, referrals);
    }

    public static RideRequests requests(RideRequestRepository rideRequests, SubscriptionRepository subscriptions, RouteOffers routes,
                                        RouteBookings bookings, Trips trips, Matches matches, Stops stops, People people,
                                        DriverPointService points, ReferralService referrals, PushService pushes, FeatureFlags features,
                                        PassengerIntentService intents, UserRepository users) {
        return new RideRequestService(rideRequests, subscriptions, routes, bookings, trips, matches, stops, people,
                points, referrals, pushes, features, intents, users);
    }
}
