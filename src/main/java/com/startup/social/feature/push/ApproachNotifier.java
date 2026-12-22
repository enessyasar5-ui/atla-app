package com.startup.social.feature.push;

import com.startup.social.entity.RideRequest;
import com.startup.social.entity.RideRequestStatus;
import com.startup.social.entity.TripSession;
import com.startup.social.repository.RideRequestRepository;
import com.startup.social.repository.TripSessionRepository;
import com.startup.social.transport.road.RoutePolylineMatcher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * "Sürücün yaklaşıyor" bildirimi (özellik: push). Sürücünün canlı konumu onaylı ve henüz binmemiş bir yolcunun
 * biniş noktasına {@value #APPROACH_METERS} m'den fazla yaklaştığında yolcuya bir kez bildirim gider
 * (şehir içinde ≈ 2 dakika).
 */
@Component
public class ApproachNotifier {

    static final double APPROACH_METERS = 700;

    private final TripSessionRepository tripSessionRepository;
    private final RideRequestRepository rideRequestRepository;
    private final PushService pushService;
    private final Set<Long> notified = ConcurrentHashMap.newKeySet();

    public ApproachNotifier(TripSessionRepository tripSessionRepository,
                            RideRequestRepository rideRequestRepository,
                            PushService pushService) {
        this.tripSessionRepository = tripSessionRepository;
        this.rideRequestRepository = rideRequestRepository;
        this.pushService = pushService;
    }

    @Transactional(readOnly = true)
    public void onDriverLocation(Long tripId, double latitude, double longitude) {
        if (!pushService.configured()) {
            return;
        }
        TripSession trip = tripSessionRepository.findById(tripId).orElse(null);
        if (trip == null || trip.getRouteOffer() == null) {
            return;
        }
        for (RideRequest request : rideRequestRepository.findAllByRouteOfferId(trip.getRouteOffer().getId())) {
            if (request.getStatus() != RideRequestStatus.APPROVED
                    || request.getPassengerBoardedAt() != null
                    || request.getOriginStop() == null
                    || notified.contains(request.getId())) {
                continue;
            }
            double distance = RoutePolylineMatcher.distanceMeters(latitude, longitude,
                    request.getOriginStop().getLatitude(), request.getOriginStop().getLongitude());
            if (distance <= APPROACH_METERS && notified.add(request.getId())) {
                pushService.notifyUser(request.getPassenger().getId(), "Sürücün yaklaşıyor",
                        "Yaklaşık 2 dakika içinde biniş noktasında. Durağa çık.", "/transport", "approach-" + request.getId());
            }
        }
    }
}
