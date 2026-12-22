package com.startup.social.transport.road;

public record RoutePolylineMatch(
        double latitude,
        double longitude,
        int distanceMeters,
        int offsetMeters
) {
}
