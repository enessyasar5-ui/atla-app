package com.startup.social.transport.request;

import com.startup.social.transport.pairing.Pairing;
import com.startup.social.account.Accounts;
import com.startup.social.config.FeatureFlags;
import com.startup.social.feature.push.PushService;
import com.startup.social.feature.referral.ReferralService;
import com.startup.social.repository.RideRequestRepository;
import com.startup.social.subscription.Subscriptions;
import com.startup.social.driver.DriverPoints;
import com.startup.social.transport.waiting.WaitingPassengers;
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

    public static RouteBookings bookings(RideRequestRepository rideRequests, DriverPoints points, ReferralService referrals) {
        return new RideBookings(rideRequests, points, referrals);
    }

    public static RideRequests requests(RideRequestRepository rideRequests, Subscriptions subscriptions, RouteOffers routes,
                                        RouteBookings bookings, Trips trips, Matches matches, Stops stops, People people,
                                        DriverPoints points, ReferralService referrals, PushService pushes, FeatureFlags features,
                                        WaitingPassengers intents, Accounts accounts, Pairing pairing) {
        return new RideRequestService(rideRequests, subscriptions, routes, bookings, trips, matches, stops, people,
                points, referrals, pushes, features, intents, accounts, pairing);
    }
}
