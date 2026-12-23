package com.startup.social.transport.request;

import com.startup.social.transport.pairing.Pairing;
import com.startup.social.account.Accounts;
import com.startup.social.config.FeatureFlags;
import com.startup.social.feature.push.Pushes;
import com.startup.social.feature.referral.Referrals;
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

    public static RouteBookings bookings(RideRequestRepository rideRequests, DriverPoints points, Referrals referrals) {
        return new RideBookings(rideRequests, points, referrals);
    }

    public static RideRequests requests(RideRequestRepository rideRequests, Subscriptions subscriptions, RouteOffers routes,
                                        RouteBookings bookings, Trips trips, Matches matches, Stops stops, People people,
                                        DriverPoints points, Referrals referrals, Pushes pushes, FeatureFlags features,
                                        WaitingPassengers intents, Accounts accounts, Pairing pairing) {
        Rides rides = new Rides(rideRequests, routes, pushes);
        RideViews views = new RideViews(routes, trips, people, features);
        Boarding boarding = new Boarding(rides, views, routes, trips, accounts, features);
        return new RideRequestService(rideRequests, subscriptions, routes, bookings, trips, stops, people,
                points, referrals, intents, pairing, new RideStops(matches, stops), rides, views, boarding);
    }
}
