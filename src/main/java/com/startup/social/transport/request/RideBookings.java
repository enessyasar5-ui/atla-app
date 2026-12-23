package com.startup.social.transport.request;

import com.startup.social.dto.RouteGeometryPointDTO;
import com.startup.social.entity.RideRequest;
import com.startup.social.entity.RideRequestStatus;
import com.startup.social.repository.RideRequestRepository;
import com.startup.social.feature.referral.ReferralService;
import com.startup.social.driver.DriverPoints;
import com.startup.social.transport.offer.RouteBookings;
import com.startup.social.transport.road.NoStopRange;
import com.startup.social.transport.road.RoutePolylineMatch;
import com.startup.social.transport.road.RoutePolylineMatcher;
import com.startup.social.transport.shared.Inputs;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** İlan modülünün yolcu sorularına cevap ({@link RouteBookings}). */
@Component
class RideBookings implements RouteBookings {

    private final RideRequestRepository rideRequests;
    private final DriverPoints points;
    private final ReferralService referrals;

    RideBookings(RideRequestRepository rideRequests, DriverPoints points, ReferralService referrals) {
        this.rideRequests = rideRequests;
        this.points = points;
        this.referrals = referrals;
    }

    @Override
    public int bookedSeats(Long routeOfferId) {
        return rideRequests.findAllByRouteOfferId(routeOfferId).stream()
                .filter(existing -> EnumSet.of(RideRequestStatus.PENDING, RideRequestStatus.APPROVED).contains(existing.getStatus()))
                .mapToInt(RideRequest::getRequestedSeats)
                .sum();
    }

    @Override
    public List<ApprovedPickup> approvedPickups(Long routeOfferId) {
        return approved(routeOfferId).stream()
                .map(request -> new ApprovedPickup(request.getOriginStop(), request.getPickupRouteOffsetMeters(),
                        request.getOwnPickup() != null))
                .toList();
    }

    @Override
    public Set<Long> approvedRoutes(Long passengerId) {
        return Set.copyOf(rideRequests.findApprovedRouteIds(passengerId));
    }

    @Override
    public void routeRedrawn(Long routeOfferId, List<RouteGeometryPointDTO> path, List<NoStopRange> noStopRanges) {
        if (path == null || path.size() < 2) {
            return;
        }

        List<RideRequest> approved = approved(routeOfferId);
        for (RideRequest request : approved) {
            if (request.getOriginStop() != null) {
                RoutePolylineMatch pickupMatch = RoutePolylineMatcher.findNearestAllowedPoint(
                        path,
                        request.getOriginStop().getLatitude(),
                        request.getOriginStop().getLongitude(),
                        request.getOwnPickup() == null ? noStopRanges : List.of()
                );
                request.setPickupRouteOffsetMeters(pickupMatch.offsetMeters());
                request.setPickupWalkMeters((int) Math.round(RoutePolylineMatcher.distanceMeters(
                        request.getRequestedPickupLatitude() == null
                                ? request.getOriginStop().getLatitude()
                                : request.getRequestedPickupLatitude(),
                        request.getRequestedPickupLongitude() == null
                                ? request.getOriginStop().getLongitude()
                                : request.getRequestedPickupLongitude(),
                        pickupMatch.latitude(),
                        pickupMatch.longitude()
                )));
            }

            if (request.getDestinationStop() != null) {
                RoutePolylineMatch dropoffMatch = RoutePolylineMatcher.findNearestAllowedPoint(
                        path,
                        request.getDestinationStop().getLatitude(),
                        request.getDestinationStop().getLongitude(),
                        noStopRanges
                );
                request.setDropoffRouteOffsetMeters(dropoffMatch.offsetMeters());
                request.setDestinationWalkMeters((int) Math.round(RoutePolylineMatcher.distanceMeters(
                        request.getRequestedDestinationLatitude() == null
                                ? request.getDestinationStop().getLatitude()
                                : request.getRequestedDestinationLatitude(),
                        request.getRequestedDestinationLongitude() == null
                                ? request.getDestinationStop().getLongitude()
                                : request.getRequestedDestinationLongitude(),
                        dropoffMatch.latitude(),
                        dropoffMatch.longitude()
                )));
            }
        }
        rideRequests.saveAll(approved);
    }

    @Override
    public void closeAll(Long routeOfferId) {
        List<RideRequest> openRequests = rideRequests.findAllByRouteOfferId(routeOfferId).stream()
                .filter(r -> EnumSet.of(RideRequestStatus.PENDING, RideRequestStatus.APPROVED).contains(r.getStatus()))
                .toList();
        for (RideRequest r : openRequests) {
            if (r.getStatus() == RideRequestStatus.APPROVED) {
                r.setStatus(RideRequestStatus.COMPLETED);
                points.award(r);
                referrals.onRideCompleted(r);
            } else {
                r.setStatus(RideRequestStatus.CANCELLED);
            }
        }
        if (!openRequests.isEmpty()) {
            rideRequests.saveAll(openRequests);
        }
    }

    private List<RideRequest> approved(Long routeOfferId) {
        // @EntityGraph'sız sorgu: aynı oturumda yeni kaydedilmiş rota ile Hibernate hatasını önler (bkz. repository notu).
        return rideRequests.findAllByRouteOfferIdAndStatus(routeOfferId, RideRequestStatus.APPROVED).stream()
                .sorted(Comparator
                        .comparing((RideRequest request) -> Inputs.metersOrFar(request.getPickupRouteOffsetMeters()))
                        .thenComparing(RideRequest::getCreatedAt, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }
}
