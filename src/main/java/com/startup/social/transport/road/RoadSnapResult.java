package com.startup.social.transport.road;

public record RoadSnapResult(
        double latitude,
        double longitude,
        String provider,
        boolean snappedToRoad
) {
}
