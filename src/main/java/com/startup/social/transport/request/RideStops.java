package com.startup.social.transport.request;

import com.startup.social.dto.RideRequestCreateRequestDTO;
import com.startup.social.dto.RouteMatchRequestDTO;
import com.startup.social.dto.RouteMatchResponseDTO;
import com.startup.social.entity.RideRequest;
import com.startup.social.entity.RouteOffer;
import com.startup.social.entity.TripSession;
import com.startup.social.entity.User;
import com.startup.social.entity.VirtualStop;
import com.startup.social.exception.ConflictException;
import com.startup.social.transport.match.Matches;
import com.startup.social.transport.shared.Inputs;
import com.startup.social.transport.stop.Stops;

import org.springframework.stereotype.Component;

/** Yolcu nerede biner, nerede iner: haritada seçtiği yere göre eşleşmenin bulduğu durak ya da listeden seçtiği durak. */
@Component
class RideStops {

    private final Matches matches;
    private final Stops stops;

    RideStops(Matches matches, Stops stops) {
        this.matches = matches;
        this.stops = stops;
    }

    /** Yolcunun ineceği ve bineceği duraklar. {@code match}, yalnız yolcu haritada yer seçtiyse vardır. */
    record Choice(VirtualStop origin, VirtualStop destination, RouteMatchResponseDTO match) {
    }

    Choice choose(User user, RouteOffer routeOffer, TripSession activeTrip, RideRequestCreateRequestDTO request, int requestedSeats) {
        RouteMatchResponseDTO routeMatch = null;
        VirtualStop selectedOriginStop;
        VirtualStop selectedDestinationStop;

        if (hasCoordinateRideRequest(request)) {
            requireCompleteCoordinateRideRequest(request);
            routeMatch = matches.check(routeOffer, activeTrip, request, requestedSeats);
            if (!routeMatch.isRequestable()) {
                throw new ConflictException("Ride request is not available for this route: " + routeMatch.getRejectionReason());
            }
            selectedOriginStop = stops.saveForRide(
                    user,
                    routeOffer,
                    safeStopName(request.getPickupName(), "Sanal durak"),
                    routeMatch.getPickupLatitude(),
                    routeMatch.getPickupLongitude()
            );
            selectedDestinationStop = stops.saveForRide(
                    user,
                    routeOffer,
                    safeStopName(request.getDestinationName(), "Hedefe en yakin inis"),
                    routeMatch.getDropoffLatitude(),
                    routeMatch.getDropoffLongitude()
            );
        } else {
            selectedOriginStop = resolveRideRequestStop(
                    user,
                    request.getOriginStopId(),
                    routeOffer.getOriginStop(),
                    "origin"
            );
            selectedDestinationStop = resolveRideRequestStop(
                    user,
                    request.getDestinationStopId(),
                    routeOffer.getDestinationStop(),
                    "destination"
            );
        }
        return new Choice(selectedOriginStop, selectedDestinationStop, routeMatch);
    }

    /** Arama bu sürücüyü gösteriyorsa (başka uygun sürücü yoksa) talep de kabul edilir; iki ekran çelişmez. */
    boolean stillSuggested(User passenger, RouteOffer route, RideRequestCreateRequestDTO request, int seats) {
        RouteMatchRequestDTO search = new RouteMatchRequestDTO();
        search.setContext(route.getContext().name());
        search.setRequestedSeats(seats);
        if (hasCoordinateRideRequest(request)) {
            search.setPickupLatitude(request.getPickupLatitude());
            search.setPickupLongitude(request.getPickupLongitude());
            search.setDestinationLatitude(request.getDestinationLatitude());
            search.setDestinationLongitude(request.getDestinationLongitude());
            search.setMaxPickupWalkMeters(request.getMaxPickupWalkMeters());
            search.setMaxDestinationWalkMeters(request.getMaxDestinationWalkMeters());
        } else {
            search.setPickupLatitude(route.getOriginStop().getLatitude());
            search.setPickupLongitude(route.getOriginStop().getLongitude());
            search.setDestinationLatitude(route.getDestinationStop().getLatitude());
            search.setDestinationLongitude(route.getDestinationStop().getLongitude());
        }
        return matches.find(passenger, search).stream().anyMatch(match -> match.getRouteOfferId().equals(route.getId()));
    }

    static void remember(RideRequest rideRequest, RouteMatchResponseDTO routeMatch) {
        if (routeMatch == null) {
            return;
        }

        rideRequest.setRequestedPickupLatitude(routeMatch.getRequestedPickupLatitude());
        rideRequest.setRequestedPickupLongitude(routeMatch.getRequestedPickupLongitude());
        rideRequest.setRequestedDestinationLatitude(routeMatch.getRequestedDestinationLatitude());
        rideRequest.setRequestedDestinationLongitude(routeMatch.getRequestedDestinationLongitude());
        rideRequest.setPickupWalkMeters(routeMatch.getPickupWalkMeters());
        rideRequest.setDestinationWalkMeters(routeMatch.getDestinationWalkMeters());
        rideRequest.setPickupRouteOffsetMeters(routeMatch.getPickupRouteOffsetMeters());
        rideRequest.setDropoffRouteOffsetMeters(routeMatch.getDropoffRouteOffsetMeters());
        rideRequest.setMatchQuality(routeMatch.getMatchQuality());
        rideRequest.setOwnPickup(routeMatch.getOwnPickup());
        rideRequest.setMatchProvider(routeMatch.getPickupSnapProvider()
                + "+"
                + routeMatch.getDestinationSnapProvider()
                + "+ROUTE_POLYLINE");
    }

    private VirtualStop resolveRideRequestStop(User user,
                                               Long requestedStopId,
                                               VirtualStop defaultStop,
                                               String label) {
        if (requestedStopId == null) {
            return defaultStop;
        }
        return stops.find(user, requestedStopId, label);
    }

    private static boolean hasCoordinateRideRequest(RideRequestCreateRequestDTO request) {
        return request.getPickupLatitude() != null
                || request.getPickupLongitude() != null
                || request.getDestinationLatitude() != null
                || request.getDestinationLongitude() != null;
    }

    private static void requireCompleteCoordinateRideRequest(RideRequestCreateRequestDTO request) {
        Inputs.checkCoordinate(request.getPickupLatitude(), request.getPickupLongitude(), "pickup");
        Inputs.checkCoordinate(request.getDestinationLatitude(), request.getDestinationLongitude(), "destination");
    }

    private static String safeStopName(String requestedName, String fallback) {
        return requestedName == null || requestedName.isBlank() ? fallback : requestedName.trim();
    }
}
