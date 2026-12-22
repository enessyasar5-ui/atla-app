package com.startup.social.transport.waiting;

import com.startup.social.dto.RouteGeometryPointDTO;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RouteFitTest {

    // Yaklaşık 21 km düz yol, arada hiç köşe noktası yok
    private static final List<RouteGeometryPointDTO> STRAIGHT_ROAD = List.of(point(38.6076, 27.0703), point(38.4491, 27.2048));

    @Test
    void somebodyBesideALongStraightRoadIsNear() {
        RouteFit fit = RouteFit.of(STRAIGHT_ROAD, 38.5600, 27.1106, 38.4808, 27.1779, 2_000).orElseThrow();
        assertTrue(fit.pickup().distanceMeters() < 100, "yola uzaklık: " + fit.pickup().distanceMeters());
        assertTrue(fit.pickup().offsetMeters() < fit.dropoff().offsetMeters());
    }

    @Test
    void theOtherDirectionDoesNotFit() {
        assertFalse(RouteFit.of(STRAIGHT_ROAD, 38.4808, 27.1779, 38.5600, 27.1106, 2_000).isPresent());
    }

    @Test
    void bothEndsMustBeNear() {
        assertFalse(RouteFit.of(STRAIGHT_ROAD, 38.5600, 27.1106, 38.4808, 27.3000, 2_000).isPresent());
        assertFalse(RouteFit.of(STRAIGHT_ROAD, 38.5600, 27.0000, 38.4808, 27.1779, 2_000).isPresent());
    }

    @Test
    void withoutAPathNothingFits() {
        assertEquals(java.util.Optional.empty(), RouteFit.of(List.of(), 38.5, 27.1, 38.4, 27.2, 2_000));
    }

    private static RouteGeometryPointDTO point(double latitude, double longitude) {
        RouteGeometryPointDTO point = new RouteGeometryPointDTO();
        point.setLatitude(latitude);
        point.setLongitude(longitude);
        return point;
    }
}
