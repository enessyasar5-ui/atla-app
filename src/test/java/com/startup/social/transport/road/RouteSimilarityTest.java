package com.startup.social.transport.road;

import com.startup.social.dto.RouteGeometryPointDTO;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RouteSimilarityTest {

    // ~2.2 km doğu-batı düz yol
    private static final List<RouteGeometryPointDTO> STRAIGHT = List.of(
            point(0.0, 0.0), point(0.0, 0.02)
    );

    @Test
    void sameRoadWithDifferentVertices_isSameRoute() {
        // Aynı yol, Google başka noktalarla + 20 m kaymayla kodlamış
        List<RouteGeometryPointDTO> sameRoad = List.of(
                point(0.0, 0.0), point(0.0002, 0.005), point(0.0001, 0.012), point(0.0, 0.02)
        );
        assertTrue(RouteSimilarity.isSameRoute(STRAIGHT, sameRoad));
    }

    @Test
    void detourThroughAnotherRoad_isDifferentRoute() {
        // Ortada ~1.1 km kuzeye sapan gerçek alternatif
        List<RouteGeometryPointDTO> detour = List.of(
                point(0.0, 0.0), point(0.01, 0.005), point(0.01, 0.015), point(0.0, 0.02)
        );
        assertFalse(RouteSimilarity.isSameRoute(STRAIGHT, detour));
    }

    @Test
    void routeWithSmallDetour_isStillDifferentWhenDetourIsLong() {
        // Yolun yarısını kapsayan ama diğer yarısında ayrılan rota
        List<RouteGeometryPointDTO> halfShared = List.of(
                point(0.0, 0.0), point(0.0, 0.01), point(0.008, 0.015), point(0.0, 0.02)
        );
        assertFalse(RouteSimilarity.isSameRoute(STRAIGHT, halfShared));
    }

    private static RouteGeometryPointDTO point(double latitude, double longitude) {
        return new RouteGeometryPointDTO(latitude, longitude);
    }
}
