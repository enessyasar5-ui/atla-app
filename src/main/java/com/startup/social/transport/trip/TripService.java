package com.startup.social.transport.trip;

import com.startup.social.dto.TripSessionResponseDTO;
import com.startup.social.entity.RouteOffer;
import com.startup.social.entity.TripSession;
import com.startup.social.entity.TripSessionStatus;
import com.startup.social.entity.User;
import com.startup.social.exception.ConflictException;
import com.startup.social.exception.ForbiddenException;
import com.startup.social.repository.TripSessionRepository;
import com.startup.social.transport.waiting.WaitingPassengers;
import com.startup.social.transport.offer.RouteBookings;
import com.startup.social.transport.offer.RouteOffers;
import com.startup.social.transport.offer.RouteTrips;
import com.startup.social.transport.shared.People;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Service
class TripService implements Trips {

    private final TripSessionRepository trips;
    private final RouteTrips routeTrips;
    private final RouteOffers routes;
    private final RouteBookings bookings;
    private final People people;
    private final WaitingPassengers waiting;

    TripService(TripSessionRepository trips, RouteTrips routeTrips, RouteOffers routes, RouteBookings bookings,
                People people, WaitingPassengers waiting) {
        this.trips = trips;
        this.routeTrips = routeTrips;
        this.routes = routes;
        this.bookings = bookings;
        this.people = people;
        this.waiting = waiting;
    }

    @Transactional
    @Override
    public TripSessionResponseDTO start(User user, Long routeOfferId) {
        people.requireApprovedDriver(user);

        RouteOffer routeOffer = routes.lock(routeOfferId);

        if (!routeOffer.getDriver().getId().equals(user.getId())) {
            throw new ForbiddenException("Only the route driver can start this trip");
        }
        routes.ensurePath(routeOffer);

        Optional<TripSession> existingRouteTrip = active(routeOfferId);
        if (existingRouteTrip.isPresent()) {
            if (!existingRouteTrip.get().getDriver().getId().equals(user.getId())) {
                throw new ConflictException("This route is already started by another driver session");
            }
            return toTripSessionResponse(existingRouteTrip.get());
        }

        trips.findFirstByDriver_IdAndStatusOrderByStartedAtDesc(user.getId(), TripSessionStatus.STARTED)
                .ifPresent(activeTrip -> {
                    throw new ConflictException("TRIP_ALREADY_ACTIVE", "Driver already has an active trip");
                });

        TripSession tripSession = new TripSession();
        tripSession.setRouteOffer(routeOffer);
        tripSession.setDriver(user);
        tripSession.setStatus(TripSessionStatus.STARTED);
        tripSession.setStartedAt(LocalDateTime.now());
        TripSession saved = trips.save(tripSession);

        // Havuzdaki yolcu niyetlerini bu rota ile eşleştir ve snap uygula
        waiting.tripStarted(saved);

        return toTripSessionResponse(saved);
    }

    @Transactional
    @Override
    public TripSessionResponseDTO end(User user, Long routeOfferId) {
        RouteOffer routeOffer = routes.lock(routeOfferId);

        if (!routeOffer.getDriver().getId().equals(user.getId())) {
            throw new ForbiddenException("Only the route driver can end this trip");
        }

        TripSession activeTrip = active(routeOfferId)
                .orElseThrow(() -> new ConflictException("NO_ACTIVE_TRIP", "No active trip exists for this route"));

        if (!activeTrip.getDriver().getId().equals(user.getId())) {
            throw new ForbiddenException("Only the route driver can end this trip");
        }

        activeTrip.setStatus(TripSessionStatus.ENDED);
        activeTrip.setEndedAt(LocalDateTime.now());
        TripSession savedTrip = trips.save(activeTrip);

        // Açık talep kalırsa bir sonraki sefere taşınır: duraklar bozulur, koltuk dolu görünür.
        bookings.closeAll(routeOfferId);

        return toTripSessionResponse(savedTrip);
    }

    @Override
    public Optional<TripSession> find(Long tripId) {
        return trips.findById(tripId);
    }

    @Override
    public Optional<TripSession> active(Long routeOfferId) {
        return routeTrips.active(routeOfferId);
    }

    @Override
    public List<TripSession> allActive() {
        return trips.findAllByStatusOrderByStartedAtDesc(TripSessionStatus.STARTED);
    }

    private TripSessionResponseDTO toTripSessionResponse(TripSession tripSession) {
        RouteOffer routeOffer = tripSession.getRouteOffer();
        TripSessionResponseDTO dto = new TripSessionResponseDTO();
        dto.setId(tripSession.getId());
        dto.setRouteOfferId(routeOffer.getId());
        dto.setDriverId(tripSession.getDriver().getId());
        dto.setDriverName(tripSession.getDriver().getFullName());
        dto.setStatus(tripSession.getStatus().name());
        dto.setStartedAt(tripSession.getStartedAt());
        dto.setEndedAt(tripSession.getEndedAt());
        dto.setContext(routeOffer.getContext().name());
        dto.setOriginStopId(routeOffer.getOriginStop().getId());
        dto.setOriginStopName(routeOffer.getOriginStop().getName());
        dto.setOriginLatitude(routeOffer.getOriginStop().getLatitude());
        dto.setOriginLongitude(routeOffer.getOriginStop().getLongitude());
        dto.setDestinationStopId(routeOffer.getDestinationStop().getId());
        dto.setDestinationStopName(routeOffer.getDestinationStop().getName());
        dto.setDestinationLatitude(routeOffer.getDestinationStop().getLatitude());
        dto.setDestinationLongitude(routeOffer.getDestinationStop().getLongitude());
        dto.setRouteEncodedPolyline(routeOffer.getRouteEncodedPolyline());
        dto.setRoutePath(routes.path(routeOffer));
        dto.setRouteDistanceMeters(routeOffer.getRouteDistanceMeters());
        dto.setRouteDurationSeconds(routeOffer.getRouteDurationSeconds());
        dto.setRoutingProvider(routeOffer.getRoutingProvider());
        people.driverProfile(routeOffer.getDriver().getId()).ifPresent(driverProfile -> {
            dto.setDriverRewardPointBalance(driverProfile.getRewardPointBalance());
            dto.setRewardPointsPerPassenger(driverProfile.getRewardPointsPerPassenger());
        });
        return dto;
    }
}
