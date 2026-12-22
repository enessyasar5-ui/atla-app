package com.startup.social.transport.trip;

import com.startup.social.entity.TripSession;
import com.startup.social.entity.TripSessionStatus;
import com.startup.social.repository.TripSessionRepository;
import com.startup.social.transport.offer.RouteTrips;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/** İlan modülünün sefer sorusuna cevap ({@link RouteTrips}). */
@Component
class ActiveTrips implements RouteTrips {

    private final TripSessionRepository trips;

    ActiveTrips(TripSessionRepository trips) {
        this.trips = trips;
    }

    @Override
    public Optional<TripSession> active(Long routeOfferId) {
        return trips.findFirstByRouteOffer_IdAndStatusOrderByStartedAtDesc(routeOfferId, TripSessionStatus.STARTED);
    }

    @Override
    public Map<Long, TripSession> active(Collection<Long> routeOfferIds) {
        if (routeOfferIds.isEmpty()) {
            return Map.of();
        }
        return trips.findAllByRouteOffer_IdInAndStatus(List.copyOf(routeOfferIds), TripSessionStatus.STARTED).stream()
                .collect(Collectors.toMap(
                        trip -> trip.getRouteOffer().getId(),
                        trip -> trip,
                        (left, right) -> left.getStartedAt().isAfter(right.getStartedAt()) ? left : right));
    }
}
