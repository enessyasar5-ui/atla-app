package com.startup.social.transport.road;

import com.startup.social.dto.RouteGeometryPointDTO;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Düz bir doğu-batı rotası: (38.45, 27.10) → (38.45, 27.13), ≈ 2.6 km, araç DOĞUYA gidiyor.
 * Sağdan trafik: aracın sağı = GÜNEY (enlem küçük), solu = KUZEY.
 * 0.0001° enlem ≈ 11 m.
 */
class StopPointSelectorTest {

    private static final double LAT = 38.45;
    private static final List<RouteGeometryPointDTO> ROUTE = List.of(point(LAT, 27.10), point(LAT, 27.13));

    @Test
    void prefersBusStopOnTheDriversSide() {
        BusStopIndex.BusStop southStop = new BusStopIndex.BusStop(1, "Güney Durağı", LAT - 0.0001, 27.115, "ANADOLU CADDESİ");
        Optional<StopPointSelector.StopPoint> point = StopPointSelector.select(
                ROUTE, List.of(), List.of(southStop), LAT - 0.002, 27.114, 600);

        assertTrue(point.isPresent());
        assertEquals(StopPointSelector.PointType.BUS_STOP, point.get().type());
        assertEquals("Güney Durağı", point.get().name());
    }

    @Test
    void ignoresBusStopOnTheOppositeCarriageway() {
        BusStopIndex.BusStop northStop = new BusStopIndex.BusStop(2, "Karşı Durak", LAT + 0.0001, 27.115, "ANADOLU CADDESİ");
        Optional<StopPointSelector.StopPoint> point = StopPointSelector.select(
                ROUTE, List.of(), List.of(northStop), LAT + 0.002, 27.114, 600);

        assertTrue(point.isPresent());
        assertEquals(StopPointSelector.PointType.MAIN_STREET, point.get().type());
    }

    @Test
    void onExpresswayOnlyBusStopsAreAllowed() {
        // Rotanın tamamı hızlı yol (Altınyol gibi)
        List<NoStopRange> expressway = List.of(new NoStopRange(0, 3_000, NoStopRange.Kind.BUS_STOP_ONLY));
        BusStopIndex.BusStop stop = new BusStopIndex.BusStop(3, "Cep Durak", LAT - 0.0001, 27.12, "ALTINYOL");

        Optional<StopPointSelector.StopPoint> withStop = StopPointSelector.select(
                ROUTE, expressway, List.of(stop), LAT - 0.003, 27.12, 600);
        Optional<StopPointSelector.StopPoint> withoutStop = StopPointSelector.select(
                ROUTE, expressway, List.of(), LAT - 0.003, 27.12, 600);

        assertEquals(StopPointSelector.PointType.BUS_STOP, withStop.orElseThrow().type());
        assertTrue(withoutStop.isEmpty(), "hızlı yolda durak yoksa yolcu alınmaz");
    }

    @Test
    void busStopInsideHardNoStopRangeIsIgnored() {
        List<NoStopRange> motorway = List.of(new NoStopRange(0, 3_000, NoStopRange.Kind.NO_STOP));
        BusStopIndex.BusStop stop = new BusStopIndex.BusStop(4, "Otoyol Kenarı", LAT - 0.0001, 27.12, "O-30");

        assertTrue(StopPointSelector.select(ROUTE, motorway, List.of(stop), LAT - 0.003, 27.12, 600).isEmpty());
    }

    @Test
    void prefersMainStreetOverNearbySideStreet() {
        // İlk 1.3 km ara sokak, sonrası cadde. Yolcu sokağın ortasının yanında; cadde 200 m ileride.
        List<NoStopRange> side = List.of(new NoStopRange(0, 1_300, NoStopRange.Kind.SIDE_STREET));
        Optional<StopPointSelector.StopPoint> point = StopPointSelector.select(
                ROUTE, side, List.of(), LAT - 0.0005, 27.1125, 600);

        assertEquals(StopPointSelector.PointType.MAIN_STREET, point.orElseThrow().type());
    }

    @Test
    void fallsBackToSideStreetWhenNoMainStreetNearby() {
        List<NoStopRange> side = List.of(new NoStopRange(0, 2_000, NoStopRange.Kind.SIDE_STREET));
        Optional<StopPointSelector.StopPoint> point = StopPointSelector.select(
                ROUTE, side, List.of(), LAT - 0.0005, 27.105, 300);

        assertEquals(StopPointSelector.PointType.SIDE_STREET, point.orElseThrow().type());
    }

    private static RouteGeometryPointDTO point(double latitude, double longitude) {
        RouteGeometryPointDTO dto = new RouteGeometryPointDTO();
        dto.setLatitude(latitude);
        dto.setLongitude(longitude);
        return dto;
    }
}
