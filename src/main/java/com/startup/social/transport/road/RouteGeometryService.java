package com.startup.social.transport.road;

import com.startup.social.entity.VirtualStop;

import java.util.List;

public interface RouteGeometryService {
    RouteGeometryResult computeRoute(VirtualStop originStop,
                                     VirtualStop destinationStop,
                                     List<VirtualStop> waypoints);

    default List<RouteGeometryResult> computeRouteCandidates(VirtualStop originStop,
                                                             VirtualStop destinationStop,
                                                             List<VirtualStop> waypoints) {
        return List.of(computeRoute(originStop, destinationStop, waypoints));
    }
}
