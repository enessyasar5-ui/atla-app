package com.startup.social.transport.request;

import com.startup.social.config.FeatureFlags;
import com.startup.social.dto.RideRequestResponseDTO;
import com.startup.social.entity.DriverProfile;
import com.startup.social.entity.RideRequest;
import com.startup.social.entity.RideRequestStatus;
import com.startup.social.entity.RouteOffer;
import com.startup.social.entity.User;
import com.startup.social.transport.offer.RouteOffers;
import com.startup.social.transport.offer.RouteView;
import com.startup.social.transport.shared.People;
import com.startup.social.transport.stop.Stops;
import com.startup.social.transport.trip.Trips;

import org.springframework.stereotype.Component;

import java.util.EnumSet;

/** Bir talebin ekranda görünen hali: PIN yalnız yolcuya, sürücünün evi yalnız kabulden sonra. */
@Component
class RideViews {

    private final RouteOffers routes;
    private final Trips trips;
    private final People people;
    private final FeatureFlags features;

    RideViews(RouteOffers routes, Trips trips, People people, FeatureFlags features) {
        this.routes = routes;
        this.trips = trips;
        this.people = people;
        this.features = features;
    }

    /** Bakan kişi yolcuysa ve talep onaylıysa PIN'i ekler (sürücü PIN'i asla görmez). */
    RideRequestResponseDTO of(RideRequest rideRequest, User viewer) {
        RideRequestResponseDTO dto = everything(rideRequest);
        boolean pinFlow = features.isEnabled("boarding-pin");
        dto.setBoardingPinRequired(pinFlow);
        if (pinFlow
                && viewer != null
                && rideRequest.getPassenger().getId().equals(viewer.getId())
                && rideRequest.getStatus() == RideRequestStatus.APPROVED
                && rideRequest.getPassengerBoardedAt() == null) {
            dto.setBoardingPin(rideRequest.getBoardingPin());
        }
        boolean isDriver = viewer != null && rideRequest.getRouteOffer().getDriver().getId().equals(viewer.getId());
        if (!isDriver && rideRequest.getStatus() != RideRequestStatus.APPROVED) {
            showOnlyTheArea(dto, rideRequest);
        }
        return dto;
    }

    /** Sürücü kabul etmeden önce (ve yolculuk bittikten sonra) yolcu, sürücünün evi yerine semtini görür. */
    private void showOnlyTheArea(RideRequestResponseDTO dto, RideRequest rideRequest) {
        RouteOffer route = rideRequest.getRouteOffer();
        RouteView.Ends ends = routes.publicEnds(route);
        if (!ends.hidden()) {
            return;
        }
        RouteView.Place origin = ends.origin();
        RouteView.Place destination = ends.destination();
        dto.setRouteOriginStopId(origin.stopId());
        dto.setRouteOriginStopName(origin.name());
        dto.setRouteOriginLatitude(origin.latitude());
        dto.setRouteOriginLongitude(origin.longitude());
        dto.setRouteDestinationStopId(destination.stopId());
        dto.setRouteDestinationStopName(destination.name());
        dto.setRouteDestinationLatitude(destination.latitude());
        dto.setRouteDestinationLongitude(destination.longitude());
        // Yolcu nokta seçmediyse biniş yeri rotanın başıdır, yani yine ev olabilir
        if (Stops.same(rideRequest.getOriginStop(), route.getOriginStop())) {
            dto.setOriginStopId(origin.stopId());
            dto.setOriginStopName(origin.name());
            dto.setOriginLatitude(origin.latitude());
            dto.setOriginLongitude(origin.longitude());
        }
        if (Stops.same(rideRequest.getDestinationStop(), route.getDestinationStop())) {
            dto.setDestinationStopId(destination.stopId());
            dto.setDestinationStopName(destination.name());
            dto.setDestinationLatitude(destination.latitude());
            dto.setDestinationLongitude(destination.longitude());
        }
        // Onaydan sonra gerçek başlangıçtan ölçülmüş olabilir
        dto.setPickupRouteOffsetMeters(null);
        dto.setDropoffRouteOffsetMeters(null);
    }

    private RideRequestResponseDTO everything(RideRequest rideRequest) {
        RouteOffer routeOffer = rideRequest.getRouteOffer();
        RideRequestResponseDTO dto = new RideRequestResponseDTO();
        dto.setId(rideRequest.getId());
        dto.setRouteOfferId(routeOffer.getId());
        dto.setRouteContext(routeOffer.getContext().name());
        dto.setRouteDepartureTime(routeOffer.getDepartureTime());
        dto.setCompanyName(routeOffer.getCompany() != null ? routeOffer.getCompany().getName() : null);
        dto.setDriverId(routeOffer.getDriver().getId());
        dto.setPassengerId(rideRequest.getPassenger().getId());
        dto.setPassengerName(rideRequest.getPassenger().getFullName());
        dto.setStatus(rideRequest.getStatus().name());
        dto.setPassengerBoarded(rideRequest.getPassengerBoardedAt() != null);
        if (EnumSet.of(RideRequestStatus.PENDING, RideRequestStatus.APPROVED).contains(rideRequest.getStatus())) {
            trips.active(routeOffer.getId())
                    .ifPresent(trip -> dto.setActiveTripId(trip.getId()));
        }
        dto.setDriverName(routeOffer.getDriver().getFullName());
        people.driverProfile(routeOffer.getDriver().getId())
                .map(DriverProfile::getVehicleProfile)
                .ifPresent(vehicle -> {
                    dto.setDriverPlateNumber(vehicle.getPlateNumber());
                    dto.setDriverVehicleType(vehicle.getVehicleType());
                    dto.setDriverVehicleBrandModel(vehicle.getBrandModel());
                    dto.setDriverVehicleColor(vehicle.getColor());
                });
        dto.setOwnPickup(rideRequest.getOwnPickup());
        dto.setOriginStopId(rideRequest.getOriginStop().getId());
        dto.setOriginStopName(rideRequest.getOriginStop().getName());
        dto.setOriginLatitude(rideRequest.getOriginStop().getLatitude());
        dto.setOriginLongitude(rideRequest.getOriginStop().getLongitude());
        dto.setDestinationStopId(rideRequest.getDestinationStop().getId());
        dto.setDestinationStopName(rideRequest.getDestinationStop().getName());
        dto.setDestinationLatitude(rideRequest.getDestinationStop().getLatitude());
        dto.setDestinationLongitude(rideRequest.getDestinationStop().getLongitude());
        dto.setRouteOriginStopId(routeOffer.getOriginStop().getId());
        dto.setRouteOriginStopName(routeOffer.getOriginStop().getName());
        dto.setRouteOriginLatitude(routeOffer.getOriginStop().getLatitude());
        dto.setRouteOriginLongitude(routeOffer.getOriginStop().getLongitude());
        dto.setRouteDestinationStopId(routeOffer.getDestinationStop().getId());
        dto.setRouteDestinationStopName(routeOffer.getDestinationStop().getName());
        dto.setRouteDestinationLatitude(routeOffer.getDestinationStop().getLatitude());
        dto.setRouteDestinationLongitude(routeOffer.getDestinationStop().getLongitude());
        dto.setRequestedSeats(rideRequest.getRequestedSeats());
        dto.setRequestedPickupLatitude(rideRequest.getRequestedPickupLatitude());
        dto.setRequestedPickupLongitude(rideRequest.getRequestedPickupLongitude());
        dto.setRequestedDestinationLatitude(rideRequest.getRequestedDestinationLatitude());
        dto.setRequestedDestinationLongitude(rideRequest.getRequestedDestinationLongitude());
        dto.setPickupWalkMeters(rideRequest.getPickupWalkMeters());
        dto.setDestinationWalkMeters(rideRequest.getDestinationWalkMeters());
        dto.setPickupRouteOffsetMeters(rideRequest.getPickupRouteOffsetMeters());
        dto.setDropoffRouteOffsetMeters(rideRequest.getDropoffRouteOffsetMeters());
        dto.setMatchQuality(rideRequest.getMatchQuality());
        dto.setMatchProvider(rideRequest.getMatchProvider());
        dto.setCreatedAt(rideRequest.getCreatedAt());
        return dto;
    }
}
