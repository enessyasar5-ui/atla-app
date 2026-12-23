package com.startup.social.transport.match;

import com.startup.social.dto.RouteGeometryPointDTO;
import com.startup.social.dto.RouteMatchRequestDTO;
import com.startup.social.dto.RouteMatchResponseDTO;
import com.startup.social.entity.RouteOffer;
import com.startup.social.entity.TripSession;
import com.startup.social.transport.offer.RouteBookings;
import com.startup.social.transport.offer.RouteOffers;
import com.startup.social.transport.offer.RouteView;
import com.startup.social.transport.road.BusStopIndex;
import com.startup.social.transport.road.NoStopRange;
import com.startup.social.transport.road.RoadSnapResult;
import com.startup.social.transport.road.RoutePolylineMatch;
import com.startup.social.transport.road.RoutePolylineMatcher;
import com.startup.social.transport.road.StopPointSelector;
import com.startup.social.transport.road.WalkingDistanceService;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/** Yolcu ile bir rota birbirine uyuyor mu: nerede biner, nerede iner, ne kadar yürür, neden olmaz? */
@Component
class RouteFinder {

    private static final int MIN_PICKUP_DROPOFF_ROUTE_GAP_METERS = 100;
    /** Yürüme sınırı kuş uçuşu yarıçaptır; gerçek yaya yolu en fazla bu kadar uzun olabilir. */
    private static final double MAX_WALK_DETOUR_FACTOR = 1.5;
    private static final int MAX_WALK_DETOUR_EXTRA_METERS = 250;

    private final RouteOffers routes;
    private final RouteBookings bookings;
    private final BusStopIndex busStops;
    private final WalkingDistanceService walking;
    private final StopRules rules;

    RouteFinder(RouteOffers routes, RouteBookings bookings, BusStopIndex busStops,
                WalkingDistanceService walking, StopRules rules) {
        this.routes = routes;
        this.bookings = bookings;
        this.busStops = busStops;
        this.walking = walking;
        this.rules = rules;
    }

    RouteMatchResponseDTO match(RouteOffer routeOffer,
                                                          TripSession activeTrip,
                                                          RouteMatchRequestDTO request,
                                                          RoadSnapResult pickupSnap,
                                                          RoadSnapResult destinationSnap,
                                                          int requestedSeats,
                                                          int maxPickupWalkMeters,
                                                          int maxDestinationWalkMeters,
                                                          StopPointSelector.StopPoint ownPickup) {
        // Biniş yeri yalnızca görünen yoldan seçilir: evin önüne iğne koyup tam yerini öğrenmek mümkün olmasın.
        RouteView view = routes.viewForOthers(routeOffer);
        List<RouteGeometryPointDTO> routePath = view.path();
        RouteMatchResponseDTO dto = baseRouteMatchResponse(routeOffer, activeTrip, request, pickupSnap, destinationSnap, requestedSeats, view);
        if (routePath.size() < 2) {
            dto.setRequestable(false);
            dto.setRejectionReason("ROUTE_GEOMETRY_MISSING");
            dto.setMatchQuality("UNAVAILABLE");
            return dto;
        }

        // Biniş/iniş noktası: önce rotadaki ESHOT durağı, sonra ana cadde, son çare ara sokak.
        // Otoyol/rampa/kavşak/köprü/tünel kesin yasak; hızlı yollarda yalnızca durak cebi (bkz. StopPointSelector).
        List<NoStopRange> noStopRanges = rules.ranges(view);
        Optional<StopPointSelector.StopPoint> pickupPoint = ownPickup != null ? Optional.of(ownPickup) : StopPointSelector.select(
                routePath, noStopRanges,
                busStops.within(request.getPickupLatitude(), request.getPickupLongitude(), maxPickupWalkMeters),
                request.getPickupLatitude(), request.getPickupLongitude(), maxPickupWalkMeters);
        Optional<StopPointSelector.StopPoint> dropoffPoint = StopPointSelector.select(
                routePath, noStopRanges,
                busStops.within(request.getDestinationLatitude(), request.getDestinationLongitude(), maxDestinationWalkMeters),
                request.getDestinationLatitude(), request.getDestinationLongitude(), maxDestinationWalkMeters);
        if (pickupPoint.isEmpty() || dropoffPoint.isEmpty()) {
            dto.setRequestable(false);
            dto.setRejectionReason("NO_SAFE_STOP_POINT");
            dto.setMatchQuality("UNAVAILABLE");
            return dto;
        }
        StopPointSelector.StopPoint pickup = pickupPoint.get();
        StopPointSelector.StopPoint dropoff = dropoffPoint.get();
        RoutePolylineMatch pickupMatch = new RoutePolylineMatch(pickup.latitude(), pickup.longitude(), pickup.walkMeters(), pickup.offsetMeters());
        RoutePolylineMatch dropoffMatch = new RoutePolylineMatch(dropoff.latitude(), dropoff.longitude(), dropoff.walkMeters(), dropoff.offsetMeters());
        dto.setPickupPointType(pickup.type().name());
        dto.setPickupPointName(pickup.name());
        dto.setDropoffPointType(dropoff.type().name());
        dto.setDropoffPointName(dropoff.name());
        dto.setWalkDistanceSource("STRAIGHT_LINE");

        int pickupWalkMeters = (int) Math.round(RoutePolylineMatcher.distanceMeters(
                request.getPickupLatitude(),
                request.getPickupLongitude(),
                pickupMatch.latitude(),
                pickupMatch.longitude()
        ));
        int destinationWalkMeters = (int) Math.round(RoutePolylineMatcher.distanceMeters(
                request.getDestinationLatitude(),
                request.getDestinationLongitude(),
                dropoffMatch.latitude(),
                dropoffMatch.longitude()
        ));
        int reservedSeats = bookings.bookedSeats(routeOffer.getId());
        int remainingSeats = Math.max(0, routeOffer.getAvailableSeats() - reservedSeats);

        dto.setPickupLatitude(pickupMatch.latitude());
        dto.setPickupLongitude(pickupMatch.longitude());
        dto.setDropoffLatitude(dropoffMatch.latitude());
        dto.setDropoffLongitude(dropoffMatch.longitude());
        dto.setPickupWalkMeters(pickupWalkMeters);
        dto.setDestinationWalkMeters(destinationWalkMeters);
        dto.setPickupRouteOffsetMeters(pickupMatch.offsetMeters());
        dto.setDropoffRouteOffsetMeters(dropoffMatch.offsetMeters());
        dto.setReservedSeats(reservedSeats);
        dto.setRemainingSeats(remainingSeats);
        dto.setMatchQuality(classifyMatchQuality(
                pickupWalkMeters,
                destinationWalkMeters,
                pickupMatch.offsetMeters(),
                dropoffMatch.offsetMeters()
        ));
        dto.setRejectionReason(routeMatchRejectionReason(
                requestedSeats,
                remainingSeats,
                pickupWalkMeters,
                destinationWalkMeters,
                pickupMatch.offsetMeters(),
                dropoffMatch.offsetMeters(),
                maxPickupWalkMeters,
                maxDestinationWalkMeters
        ));
        if (dto.getRejectionReason() == null) {
            applyRealWalkingDistances(dto, request, maxPickupWalkMeters, maxDestinationWalkMeters);
        }
        dto.setRequestable(dto.getRejectionReason() == null);
        return dto;
    }

    /**
     * Uygun görünen eşleşmede kuş uçuşu mesafeyi Google'ın gerçek yaya rotasıyla değiştirir.
     * Gerçek yol çok uzunsa (otoyolun karşısı, karşıya geçit yok) eşleşme reddedilir.
     */
    private void applyRealWalkingDistances(RouteMatchResponseDTO dto,
                                           RouteMatchRequestDTO request,
                                           int maxPickupWalkMeters,
                                           int maxDestinationWalkMeters) {
        Optional<WalkingDistanceService.WalkRoute> pickupWalk = walking.walkingRoute(
                request.getPickupLatitude(), request.getPickupLongitude(), dto.getPickupLatitude(), dto.getPickupLongitude());
        Optional<WalkingDistanceService.WalkRoute> destinationWalk = walking.walkingRoute(
                dto.getDropoffLatitude(), dto.getDropoffLongitude(), request.getDestinationLatitude(), request.getDestinationLongitude());
        if (pickupWalk.isEmpty() || destinationWalk.isEmpty()) {
            return;
        }
        dto.setPickupWalkMeters(pickupWalk.get().meters());
        dto.setDestinationWalkMeters(destinationWalk.get().meters());
        dto.setPickupWalkPolyline(pickupWalk.get().encodedPolyline());
        dto.setDropoffWalkPolyline(destinationWalk.get().encodedPolyline());
        dto.setWalkDistanceSource("GOOGLE_WALKING");
        if (pickupWalk.get().meters() > walkLimit(maxPickupWalkMeters)) {
            dto.setRejectionReason("PICKUP_TOO_FAR");
        } else if (destinationWalk.get().meters() > walkLimit(maxDestinationWalkMeters)) {
            dto.setRejectionReason("DESTINATION_TOO_FAR");
        }
    }

    private static int walkLimit(int maxStraightLineMeters) {
        return (int) Math.max(maxStraightLineMeters * MAX_WALK_DETOUR_FACTOR, maxStraightLineMeters + MAX_WALK_DETOUR_EXTRA_METERS);
    }

    private RouteMatchResponseDTO baseRouteMatchResponse(RouteOffer routeOffer,
                                                         TripSession activeTrip,
                                                         RouteMatchRequestDTO request,
                                                         RoadSnapResult pickupSnap,
                                                         RoadSnapResult destinationSnap,
                                                         int requestedSeats,
                                                         RouteView view) {
        RouteMatchResponseDTO dto = new RouteMatchResponseDTO();
        dto.setRouteOfferId(routeOffer.getId());
        dto.setActiveTripId(activeTrip.getId());
        dto.setDriverId(routeOffer.getDriver().getId());
        dto.setDriverName(routeOffer.getDriver().getFullName());
        dto.setContext(routeOffer.getContext().name());
        dto.setActiveTripStartedAt(activeTrip.getStartedAt());
        RouteView.Place origin = view.ends().origin();
        RouteView.Place destination = view.ends().destination();
        dto.setRouteOriginStopId(origin.stopId());
        dto.setRouteOriginStopName(origin.name());
        dto.setRouteOriginLatitude(origin.latitude());
        dto.setRouteOriginLongitude(origin.longitude());
        dto.setRouteDestinationStopId(destination.stopId());
        dto.setRouteDestinationStopName(destination.name());
        dto.setRouteDestinationLatitude(destination.latitude());
        dto.setRouteDestinationLongitude(destination.longitude());
        dto.setAvailableSeats(routeOffer.getAvailableSeats());
        dto.setRequestedSeats(requestedSeats);
        dto.setRequestedPickupLatitude(request.getPickupLatitude());
        dto.setRequestedPickupLongitude(request.getPickupLongitude());
        dto.setRequestedDestinationLatitude(request.getDestinationLatitude());
        dto.setRequestedDestinationLongitude(request.getDestinationLongitude());
        dto.setPickupSnapProvider(pickupSnap.provider());
        dto.setDestinationSnapProvider(destinationSnap.provider());
        dto.setPickupSnappedToRoad(pickupSnap.snappedToRoad());
        dto.setDestinationSnappedToRoad(destinationSnap.snappedToRoad());
        dto.setRouteDistanceMeters(view.distanceMeters());
        dto.setRouteDurationSeconds(view.durationSeconds());
        dto.setRoutingProvider(routeOffer.getRoutingProvider());
        dto.setRouteEncodedPolyline(view.encodedPolyline());
        dto.setRoutePath(view.path());
        return dto;
    }

    private static String routeMatchRejectionReason(int requestedSeats,
                                             int remainingSeats,
                                             int pickupWalkMeters,
                                             int destinationWalkMeters,
                                             int pickupRouteOffsetMeters,
                                             int dropoffRouteOffsetMeters,
                                             int maxPickupWalkMeters,
                                             int maxDestinationWalkMeters) {
        if (remainingSeats < requestedSeats) {
            return "NO_SEATS";
        }
        if (pickupRouteOffsetMeters + MIN_PICKUP_DROPOFF_ROUTE_GAP_METERS > dropoffRouteOffsetMeters) {
            return "ROUTE_ORDER_MISMATCH";
        }
        if (pickupWalkMeters > maxPickupWalkMeters) {
            return "PICKUP_TOO_FAR";
        }
        if (destinationWalkMeters > maxDestinationWalkMeters) {
            return "DESTINATION_TOO_FAR";
        }
        return null;
    }

    private static String classifyMatchQuality(int pickupWalkMeters,
                                        int destinationWalkMeters,
                                        int pickupRouteOffsetMeters,
                                        int dropoffRouteOffsetMeters) {
        if (pickupRouteOffsetMeters + MIN_PICKUP_DROPOFF_ROUTE_GAP_METERS > dropoffRouteOffsetMeters) {
            return "WRONG_DIRECTION";
        }

        int worstWalkMeters = Math.max(pickupWalkMeters, destinationWalkMeters);
        if (worstWalkMeters <= 250) {
            return "EXCELLENT";
        }
        if (worstWalkMeters <= 600) {
            return "GOOD";
        }
        if (worstWalkMeters <= 1_000) {
            return "FAIR";
        }
        return "FAR";
    }
}
