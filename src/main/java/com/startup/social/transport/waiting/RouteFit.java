package com.startup.social.transport.waiting;

import com.startup.social.dto.RouteGeometryPointDTO;
import com.startup.social.transport.road.RoutePolylineMatch;
import com.startup.social.transport.road.RoutePolylineMatcher;

import java.util.List;
import java.util.Optional;

/** Yolcunun gideceği yer bu yolun üstünde ve aynı yönde mi? Uzaklık köşe noktalarına değil yolun çizgisine ölçülür. */
record RouteFit(RoutePolylineMatch pickup, RoutePolylineMatch dropoff) {

    static Optional<RouteFit> of(List<RouteGeometryPointDTO> path, double pickupLatitude, double pickupLongitude,
                                 double dropoffLatitude, double dropoffLongitude, int maxDistanceMeters) {
        if (path == null || path.size() < 2) {
            return Optional.empty();
        }
        RoutePolylineMatch pickup = RoutePolylineMatcher.findNearestPoint(path, pickupLatitude, pickupLongitude);
        RoutePolylineMatch dropoff = RoutePolylineMatcher.findNearestPoint(path, dropoffLatitude, dropoffLongitude);
        boolean near = pickup.distanceMeters() <= maxDistanceMeters && dropoff.distanceMeters() <= maxDistanceMeters;
        boolean sameDirection = pickup.offsetMeters() < dropoff.offsetMeters();
        return near && sameDirection ? Optional.of(new RouteFit(pickup, dropoff)) : Optional.empty();
    }
}
