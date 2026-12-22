package com.startup.social.transport.road;

public interface RoadSnapService {
    RoadSnapResult snapToNearestRoad(double latitude, double longitude);
}
