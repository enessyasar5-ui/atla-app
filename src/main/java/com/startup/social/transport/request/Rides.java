package com.startup.social.transport.request;

import com.startup.social.entity.RideRequest;
import com.startup.social.entity.RideRequestStatus;
import com.startup.social.exception.ConflictException;
import com.startup.social.exception.NotFoundException;
import com.startup.social.feature.push.Pushes;
import com.startup.social.repository.RideRequestRepository;
import com.startup.social.transport.offer.RouteOffers;

import org.springframework.stereotype.Component;

/** Talebi kilitleyerek okumanın tek yolu ve herkesin kullandığı küçük adımlar. */
@Component
class Rides {

    private final RideRequestRepository rideRequests;
    private final RouteOffers routes;
    private final Pushes pushes;

    Rides(RideRequestRepository rideRequests, RouteOffers routes, Pushes pushes) {
        this.rideRequests = rideRequests;
        this.routes = routes;
        this.pushes = pushes;
    }

    /** Önce rota kilitlenir, talep ondan sonra okunur: aynı anda gelen ikinci istek güncel durumu görür. */
    RideRequest lock(Long rideRequestId) {
        rideRequests.findRouteOfferIdById(rideRequestId).ifPresent(routes::lock);
        return rideRequests.findById(rideRequestId)
                .orElseThrow(() -> new NotFoundException("Ride request not found with id: " + rideRequestId));
    }

    RideRequest save(RideRequest rideRequest) {
        return rideRequests.save(rideRequest);
    }

    void push(Long userId, String title, String body, String tag) {
        pushes.notifyUser(userId, title, body, "/transport", tag);
    }

    static void ensureStatus(RideRequest rideRequest, RideRequestStatus expectedStatus, String message) {
        if (rideRequest.getStatus() != expectedStatus) {
            throw new ConflictException(message);
        }
    }
}
