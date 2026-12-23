package com.startup.social.transport.offer;

import com.startup.social.dto.RouteCandidateResponseDTO;
import com.startup.social.dto.RouteOfferResponseDTO;
import com.startup.social.dto.RoutePreviewResponseDTO;
import com.startup.social.entity.ContextType;
import com.startup.social.entity.RouteOffer;
import com.startup.social.entity.TripSession;
import com.startup.social.entity.TripSessionStatus;
import com.startup.social.entity.VirtualStop;
import com.startup.social.transport.road.RouteGeometryResult;
import com.startup.social.transport.shared.People;

import org.springframework.stereotype.Component;

/** Rotanın sunucudan çıkan hali. Ne kadarının görüneceğine {@link RouteViews} karar verir. */
@Component
class RouteResponses {

    private final RoutePath path;
    private final RouteViews views;
    private final People people;

    RouteResponses(RoutePath path, RouteViews views, People people) {
        this.path = path;
        this.views = views;
        this.people = people;
    }

    RouteOfferResponseDTO route(RouteOffer routeOffer) {
        return route(routeOffer, null);
    }

    /** Sürücünün kendi ekranı: her şey tam görünür. */
    RouteOfferResponseDTO route(RouteOffer routeOffer,
                                                  TripSession activeTrip) {
        return route(routeOffer, activeTrip, views.exact(routeOffer));
    }

    RouteOfferResponseDTO route(RouteOffer routeOffer,
                                                  TripSession activeTrip,
                                                  RouteView view) {
        RouteOfferResponseDTO dto = new RouteOfferResponseDTO();
        dto.setId(routeOffer.getId());
        dto.setDriverId(routeOffer.getDriver().getId());
        dto.setContext(routeOffer.getContext().name());
        dto.setDriverName(routeOffer.getDriver().getFullName());
        dto.setCompanyName(routeOffer.getCompany() != null ? routeOffer.getCompany().getName() : null);
        RouteView.Place origin = view.ends().origin();
        RouteView.Place destination = view.ends().destination();
        dto.setOriginStopId(origin.stopId());
        dto.setOriginStopName(origin.name());
        dto.setOriginLatitude(origin.latitude());
        dto.setOriginLongitude(origin.longitude());
        dto.setDestinationStopId(destination.stopId());
        dto.setDestinationStopName(destination.name());
        dto.setDestinationLatitude(destination.latitude());
        dto.setDestinationLongitude(destination.longitude());
        dto.setDepartureTime(routeOffer.getDepartureTime());
        dto.setAvailableSeats(routeOffer.getAvailableSeats());
        dto.setCompanyOnly(routeOffer.isCompanyOnly());
        dto.setRouteEncodedPolyline(view.encodedPolyline());
        dto.setRoutePath(view.path());
        dto.setRouteDistanceMeters(view.distanceMeters());
        dto.setRouteDurationSeconds(view.durationSeconds());
        dto.setRoutingProvider(routeOffer.getRoutingProvider());
        dto.setRoutingComputedAt(routeOffer.getRoutingComputedAt());
        dto.setCoveredStopCount(routeOffer.getCoveredStopCount());
        dto.setCoveredStopIds(path.coveredStopIds(routeOffer));
        dto.setRouteCandidateSource(routeOffer.getRouteCandidateSource());
        dto.setRouteCandidateWarning(routeOffer.getRouteCandidateWarning());
        dto.setActiveTripId(activeTrip != null ? activeTrip.getId() : null);
        dto.setActiveTripStatus(activeTrip != null ? activeTrip.getStatus().name() : null);
        dto.setActiveTripStartedAt(activeTrip != null ? activeTrip.getStartedAt() : null);
        dto.setActiveForPassengers(activeTrip != null && activeTrip.getStatus() == TripSessionStatus.STARTED);
        people.driverProfile(routeOffer.getDriver().getId()).ifPresent(driverProfile -> {
            dto.setDriverRewardPointBalance(driverProfile.getRewardPointBalance());
            dto.setRewardPointsPerPassenger(driverProfile.getRewardPointsPerPassenger());
            dto.setEstimatedRewardPoints(driverProfile.getRewardPointsPerPassenger());
        });
        dto.setNotes(routeOffer.getNotes());
        return dto;
    }

    RouteCandidateResponseDTO candidate(RouteCandidateResult candidate) {
        RouteCandidateResponseDTO dto = new RouteCandidateResponseDTO();
        dto.setCandidateKey(candidate.candidateKey());
        dto.setLabel(candidate.label());
        dto.setRouteEncodedPolyline(candidate.geometry().encodedPolyline());
        dto.setRoutePath(candidate.geometry().routePath());
        dto.setDistanceMeters(candidate.geometry().distanceMeters());
        dto.setDurationSeconds(candidate.geometry().durationSeconds());
        dto.setSource(candidate.geometry().provider());
        dto.setCoveredStopCount(candidate.coveredStopCount());
        dto.setCoveredStopIds(candidate.coveredStopIds());
        dto.setCoveredStopNames(candidate.coveredStopNames());
        dto.setWarning(candidate.warning());
        dto.setRecommended(candidate.recommended());
        return dto;
    }

    RoutePreviewResponseDTO preview(ContextType context,
                                                           VirtualStop originStop,
                                                           VirtualStop destinationStop,
                                                           RouteGeometryResult routeGeometry) {
        RoutePreviewResponseDTO dto = new RoutePreviewResponseDTO();
        dto.setContext(context.name());
        dto.setOriginStopId(originStop.getId());
        dto.setOriginStopName(originStop.getName());
        dto.setOriginLatitude(originStop.getLatitude());
        dto.setOriginLongitude(originStop.getLongitude());
        dto.setDestinationStopId(destinationStop.getId());
        dto.setDestinationStopName(destinationStop.getName());
        dto.setDestinationLatitude(destinationStop.getLatitude());
        dto.setDestinationLongitude(destinationStop.getLongitude());
        dto.setRouteEncodedPolyline(routeGeometry.encodedPolyline());
        dto.setRoutePath(routeGeometry.routePath());
        dto.setRouteDistanceMeters(routeGeometry.distanceMeters());
        dto.setRouteDurationSeconds(routeGeometry.durationSeconds());
        dto.setRoutingProvider(routeGeometry.provider());
        return dto;
    }
}
