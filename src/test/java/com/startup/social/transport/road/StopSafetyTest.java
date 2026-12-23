package com.startup.social.transport.road;

import com.startup.social.dto.RouteGeometryPointDTO;
import com.startup.social.transport.road.NoStopRange.Kind;
import com.startup.social.transport.road.StopPointSelector.PointType;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Koda bilerek konan hatalardan (pitest) eski testlerin görmedikleri. Uzaklıklar elle hesaplandı:
 * 1 derece enlem 111.320 m, İzmir'de 1 derece boylam yaklaşık 87.180 m.
 */
class StopSafetyTest {

    private static final RoadRules RULES = new TurkishRoadRules("");
    /** Önce 872 m doğuya, sonra 1.113 m kuzeye. Sağdan trafik: ilk parçada sağ güneydir, ikincide doğu. */
    private static final List<RouteGeometryPointDTO> CORNER = List.of(point(38.45, 27.10), point(38.45, 27.11), point(38.46, 27.11));

    // ── Yolun türünden yasak parçalara ──

    @Test
    void aroundARoundaboutNobodyStops() {
        List<NoStopRange> ranges = RULES.ranges(List.of(
                new RouteStep(0, 1_000, "DEPART", "Yalı Blv. yönünde ilerleyin"),
                new RouteStep(1_000, 2_000, "ROUNDABOUT_RIGHT", "Döner kavşaktan Yalı Blv. yönündeki 2. çıkışa girin")), 2_000);
        assertEquals(Set.of(Kind.NO_STOP), kindsAt(ranges, 930), "80 m önce başlar");
        assertEquals(Set.of(Kind.NO_STOP), kindsAt(ranges, 1_070), "80 m sonra biter");
        assertEquals(Set.of(), kindsAt(ranges, 910));
        assertEquals(Set.of(), kindsAt(ranges, 1_090));
    }

    @Test
    void anOrdinaryTurnBlocksThirtyMetres() {
        List<NoStopRange> ranges = RULES.ranges(List.of(
                new RouteStep(0, 1_000, "DEPART", "Yalı Blv. yönünde ilerleyin"),
                new RouteStep(1_000, 2_000, "TURN_LEFT", "Yalı Blv. yönünde sola dönün")), 2_000);
        assertEquals(Set.of(Kind.NO_STOP), kindsAt(ranges, 975));
        assertEquals(Set.of(Kind.NO_STOP), kindsAt(ranges, 1_025));
        assertEquals(Set.of(), kindsAt(ranges, 965));
        assertEquals(Set.of(), kindsAt(ranges, 1_035));
        assertEquals(Set.of(), kindsAt(ranges, 10), "yolculuğun başı dönüş değildir");
    }

    @Test
    void aFastRoadIsMarkedWithFortyMetresMoreOnBothSides() {
        List<NoStopRange> ranges = RULES.ranges(List.of(
                new RouteStep(0, 1_000, "DEPART", "Yalı Blv. yönünde ilerleyin"),
                new RouteStep(1_000, 1_790, "STRAIGHT", "Yeşildere Cd./D300/D550 boyunca ilerleyin"),
                new RouteStep(1_790, 3_000, "STRAIGHT", "Yalı Blv. yönünde ilerleyin")), 3_000);
        assertTrue(kindsAt(ranges, 965).contains(Kind.BUS_STOP_ONLY));
        assertTrue(kindsAt(ranges, 1_400).contains(Kind.BUS_STOP_ONLY));
        assertTrue(kindsAt(ranges, 1_825).contains(Kind.BUS_STOP_ONLY));
        assertFalse(kindsAt(ranges, 955).contains(Kind.BUS_STOP_ONLY));
        assertFalse(kindsAt(ranges, 1_835).contains(Kind.BUS_STOP_ONLY));
    }

    @Test
    void anUnknownRoadIsMarkedWithFortyMetresMoreOnBothSides() {
        List<NoStopRange> ranges = RULES.ranges(List.of(
                new RouteStep(0, 1_000, "DEPART", "Yalı Blv. yönünde ilerleyin"),
                new RouteStep(1_000, 1_500, "STRAIGHT", "Düz devam edin"),
                new RouteStep(1_500, 3_000, "STRAIGHT", "Yalı Blv. yönünde ilerleyin")), 3_000);
        assertTrue(kindsAt(ranges, 965).contains(Kind.DOUBTFUL));
        assertTrue(kindsAt(ranges, 1_535).contains(Kind.DOUBTFUL));
        assertFalse(kindsAt(ranges, 955).contains(Kind.DOUBTFUL));
        assertFalse(kindsAt(ranges, 1_545).contains(Kind.DOUBTFUL));
    }

    @Test
    void aRampBlocksAlsoTheMetresBeforeIt() {
        List<NoStopRange> ranges = RULES.ranges(List.of(
                new RouteStep(0, 1_000, "DEPART", "Yalı Blv. yönünde ilerleyin"),
                new RouteStep(1_000, 5_000, "STRAIGHT", "Mustafa Kemal Sahil Blv. yönündeki rampaya girin")), 5_000);
        assertTrue(kindsAt(ranges, 965).contains(Kind.NO_STOP));
        assertFalse(kindsAt(ranges, 955).contains(Kind.NO_STOP));
        assertTrue(kindsAt(ranges, 1_590).contains(Kind.NO_STOP));
        assertFalse(kindsAt(ranges, 1_610).contains(Kind.NO_STOP));
    }

    @Test
    void atTheStartOnlyTheRoadUnderTheCarCounts() {
        assertEquals(RoadClass.SIDE_STREET, RULES.classify(new RouteStep(0, 200, "DEPART", "6271. Sk. yönünden Anadolu Cd. konumuna doğru ilerleyin")));
        assertEquals(RoadClass.DOUBTFUL, RULES.classify(new RouteStep(0, 200, "DEPART", "Güney yönünde konumuna doğru Anadolu Cd. üzerinden")), "adı bilinmeyen yol cadde sayılmaz");
    }

    @Test
    void theOwnerCanNameOtherFastRoads() {
        RoadRules own = new TurkishRoadRules(" Kordon Yolu , ,Sahil Yolu");
        assertEquals(RoadClass.BUS_STOP_ONLY, own.classify(new RouteStep(0, 500, "STRAIGHT", "KORDON YOLU Cd. boyunca ilerleyin")));
        assertEquals(RoadClass.BUS_STOP_ONLY, own.classify(new RouteStep(0, 500, "STRAIGHT", "Sahil Yolu Cd. boyunca ilerleyin")));
        assertEquals(RoadClass.MAIN_STREET, own.classify(new RouteStep(0, 500, "STRAIGHT", "Yalı Cd. boyunca ilerleyin")), "boş ad her yola uyardı");
        assertEquals(RoadClass.MAIN_STREET, own.classify(new RouteStep(0, 500, "STRAIGHT", "Yeşildere Cd. boyunca ilerleyin")), "liste artık başka");
        assertEquals(RoadClass.BUS_STOP_ONLY, new TurkishRoadRules(null).classify(new RouteStep(0, 500, "STRAIGHT", "Yeşildere Cd. boyunca ilerleyin")));
    }

    // ── Hangi otobüs durağı ──

    @Test
    void afterACornerTheRightSideIsTheOtherOne() {
        BusStopIndex.BusStop east = stop(1, "Doğu", 38.455, 27.1101);
        BusStopIndex.BusStop west = stop(2, "Batı", 38.455, 27.1099);
        StopPointSelector.StopPoint found = select(CORNER, List.of(), List.of(west, east), 38.455, 27.1100).orElseThrow();
        assertEquals("Doğu", found.name());
        assertEquals(872 + 557, found.offsetMeters(), 3, "rota boyunca uzaklık iki parçanın toplamı");
    }

    @Test
    void theStopWithTheShorterWalkWins() {
        BusStopIndex.BusStop far = stop(1, "Uzak", 38.4499, 27.1070);
        BusStopIndex.BusStop near = stop(2, "Yakın", 38.4499, 27.1040);
        assertEquals("Yakın", select(CORNER, List.of(), List.of(far, near), 38.449, 27.1035).orElseThrow().name());
        assertEquals("Yakın", select(CORNER, List.of(), List.of(near, far), 38.449, 27.1035).orElseThrow().name());
    }

    @Test
    void aStopOnAnotherRoadIsNotTaken() {
        // 27 m uzakta: rotanın geçtiği yolda değil
        assertEquals(PointType.MAIN_STREET, select(CORNER, List.of(), List.of(stop(1, "Arka cadde", 38.44976, 27.105)), 38.449, 27.105).orElseThrow().type());
        assertEquals(PointType.BUS_STOP, select(CORNER, List.of(), List.of(stop(1, "Kendi yolu", 38.44984, 27.105)), 38.449, 27.105).orElseThrow().type());
    }

    @Test
    void aForbiddenPieceFarAwayDoesNotCloseAStop() {
        List<NoStopRange> elsewhere = List.of(new NoStopRange(1_500, 1_900, Kind.NO_STOP));
        assertEquals(PointType.BUS_STOP, select(CORNER, elsewhere, List.of(stop(1, "Durak", 38.4499, 27.105)), 38.449, 27.105).orElseThrow().type());
    }

    @Test
    void aSideStreetFarAwayDoesNotChangeTheKindOfTheStreet() {
        // Yolcunun yanındaki yol yasak değil ama 100 m'lik cadde payı dışında; ara sokak ise yolculuğun başka yerinde
        List<NoStopRange> ranges = List.of(new NoStopRange(1_200, 1_985, Kind.SIDE_STREET));
        assertEquals(PointType.MAIN_STREET, select(CORNER, ranges, List.of(), 38.449, 27.105).orElseThrow().type());
    }

    // ── Yolcunun kendi durağı ──

    @Test
    void aPlaceTheRouteDoesNotPassIsForbiddenAndCannotBeDisputed() {
        OwnStop far = OwnStop.check(CORNER, List.of(), 38.4490, 27.105); // 111 m
        assertEquals(OwnStop.Verdict.FORBIDDEN, far.verdict());
        assertEquals(OwnStop.Reason.NOT_ON_ROUTE, far.reason());
        assertFalse(far.disputable());
        assertEquals(OwnStop.Verdict.ALLOWED, OwnStop.check(CORNER, List.of(), 38.4495, 27.105).verdict()); // 56 m
    }

    @Test
    void onlyThePieceUnderThePassengerCounts() {
        List<NoStopRange> elsewhere = List.of(new NoStopRange(1_500, 1_900, Kind.NO_STOP));
        assertEquals(OwnStop.Verdict.ALLOWED, OwnStop.check(CORNER, elsewhere, 38.45, 27.105).verdict());
    }

    @Test
    void aForbiddenRoadCanBeDisputedAndAnAdminCanOpenIt() {
        OwnStop closed = OwnStop.check(CORNER, List.of(new NoStopRange(0, 800, Kind.NO_STOP)), 38.45, 27.105);
        assertEquals(OwnStop.Reason.NO_STOP, closed.reason());
        assertTrue(closed.disputable());
        OwnStop opened = closed.approved();
        assertEquals(OwnStop.Verdict.ALLOWED, opened.verdict());
        assertEquals(closed.offsetMeters(), opened.offsetMeters());
        assertFalse(opened.disputable());
    }

    // ── Rota çizgisi ──

    @Test
    void theOffsetGoesOnAfterACorner() {
        RoutePolylineMatch match = RoutePolylineMatcher.findNearestPoint(CORNER, 38.455, 27.1105);
        assertEquals(872 + 557, match.offsetMeters(), 5);
        assertEquals(44, match.distanceMeters(), 2);
        assertEquals(27.11, match.longitude(), 0.00001);
    }

    @Test
    void anEmptyLineIsNoRoute() {
        assertFalse(RouteSimilarity.isSameRoute(null, CORNER));
        assertFalse(RouteSimilarity.isSameRoute(CORNER, List.of(point(38.45, 27.10))));
        assertTrue(RouteSimilarity.isSameRoute(CORNER, CORNER));
    }

    private static Optional<StopPointSelector.StopPoint> select(List<RouteGeometryPointDTO> path, List<NoStopRange> ranges,
                                                                List<BusStopIndex.BusStop> stops, double latitude, double longitude) {
        return StopPointSelector.select(path, ranges, stops, latitude, longitude, 600);
    }

    private static Set<Kind> kindsAt(List<NoStopRange> ranges, double offset) {
        return ranges.stream().filter(range -> range.contains(offset)).map(NoStopRange::kind).collect(Collectors.toSet());
    }

    private static BusStopIndex.BusStop stop(int id, String name, double latitude, double longitude) {
        return new BusStopIndex.BusStop(id, name, latitude, longitude, "");
    }

    private static RouteGeometryPointDTO point(double latitude, double longitude) {
        return new RouteGeometryPointDTO(latitude, longitude);
    }
}
