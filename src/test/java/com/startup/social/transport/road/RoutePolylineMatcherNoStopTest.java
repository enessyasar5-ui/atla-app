package com.startup.social.transport.road;

import com.startup.social.dto.RouteGeometryPointDTO;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RoutePolylineMatcherNoStopTest {

    // Doğu-batı düz rota, ~2226 m (ekvatorda 0.02 derece boylam)
    private static final List<RouteGeometryPointDTO> ROUTE = List.of(
            new RouteGeometryPointDTO(0.0, 0.0),
            new RouteGeometryPointDTO(0.0, 0.01),
            new RouteGeometryPointDTO(0.0, 0.02)
    );

    @Test
    void withoutRanges_behavesLikeFindNearestPoint() {
        RoutePolylineMatch plain = RoutePolylineMatcher.findNearestPoint(ROUTE, 0.001, 0.01);
        RoutePolylineMatch allowed = RoutePolylineMatcher.findNearestAllowedPoint(ROUTE, 0.001, 0.01, List.of());
        assertEquals(plain.offsetMeters(), allowed.offsetMeters());
        assertEquals(plain.distanceMeters(), allowed.distanceMeters());
    }

    @Test
    void pointNextToMotorwayPart_movesToNearestAllowedEdge() {
        // Rotanın 600 m – 1600 m arası otoyol; yolcu tam ortada (~1113 m) rotanın 110 m yanında
        List<NoStopRange> motorway = List.of(new NoStopRange(600, 1600));
        RoutePolylineMatch match = RoutePolylineMatcher.findNearestAllowedPoint(ROUTE, 0.001, 0.01, motorway);

        // En yakın izinli nokta otoyol aralığının SINIRINDA olmalı (içinde değil)
        assertTrue(match.offsetMeters() <= 600 || match.offsetMeters() >= 1600,
                "biniş otoyol parçasına düştü: offset=" + match.offsetMeters());
        // Yolcu ~1113 m hizasında: çıkış ucu (1600, 487 m uzakta) giriş ucundan (600, 513 m) daha yakın
        assertEquals(1600, match.offsetMeters(), 2);
        assertTrue(match.distanceMeters() > 400, "yürüme mesafesi otoyolu atlamayı yansıtmalı");
    }

    @Test
    void pointNearAllowedPart_isUnaffected() {
        List<NoStopRange> motorway = List.of(new NoStopRange(1500, 2226));
        RoutePolylineMatch match = RoutePolylineMatcher.findNearestAllowedPoint(ROUTE, 0.0005, 0.003, motorway);
        RoutePolylineMatch plain = RoutePolylineMatcher.findNearestPoint(ROUTE, 0.0005, 0.003);
        assertEquals(plain.offsetMeters(), match.offsetMeters());
    }

    @Test
    void wholeRouteForbidden_fallsBackToPlainNearestPoint() {
        RoutePolylineMatch match = RoutePolylineMatcher.findNearestAllowedPoint(
                ROUTE, 0.001, 0.01, List.of(new NoStopRange(-10, 5000)));
        RoutePolylineMatch plain = RoutePolylineMatcher.findNearestPoint(ROUTE, 0.001, 0.01);
        assertEquals(plain.offsetMeters(), match.offsetMeters());
    }
}
