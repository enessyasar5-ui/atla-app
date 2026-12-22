package com.startup.social.transport.road;

import com.startup.social.dto.RouteGeometryPointDTO;

import java.util.List;
import java.util.Optional;

/**
 * Yolcunun biniş (veya iniş) noktasını sürücünün rotası üzerinde seçer. Öncelik sırası:
 * <ol>
 *   <li><b>ESHOT durağı</b> — rotanın üstünde, aracın gidiş yönünün SAĞINDA, kesin yasak parçada değil.
 *       Durak cebi, caddede aracın yasal ve güvenle yanaşabildiği yer; hızlı yollarda tek seçenek.</li>
 *   <li><b>Ana cadde</b> — cadde/bulvar/yan yol, yasak ve hızlı yol parçaları dışında.</li>
 *   <li><b>Ara sokak</b> — yalnızca yakında yukarıdakiler yoksa.</li>
 * </ol>
 * Hiçbiri yoksa (rotanın yolcuya yakın her yeri otoyol/rampa ise) boş döner → eşleşme önerilmez.
 */
public final class StopPointSelector {

    public enum PointType {
        BUS_STOP, MAIN_STREET, SIDE_STREET,
        /** Yolcunun kendi seçtiği nokta (bkz. OwnStop); bu sınıf onu üretmez. */
        OWN
    }

    public record StopPoint(double latitude,
                     double longitude,
                     int offsetMeters,
                     int walkMeters,
                     PointType type,
                     String name) {
    }

    /** Durağın rota çizgisine (yol ortası) en fazla bu kadar uzak olması: şerit + kaldırım + durak cebi. */
    static final double BUS_STOP_MAX_ROAD_DISTANCE_METERS = 22;

    /** Durak bu kadar yakınsa hangi tarafta olduğu güvenle söylenemez; kabul edilir. */
    static final double BUS_STOP_SIDE_TOLERANCE_METERS = 3;

    /** ESHOT durağı, en iyi cadde noktasından bu kadar fazla yürüme gerektirse bile tercih edilir. */
    static final int BUS_STOP_EXTRA_WALK_METERS = 400;

    /** Ana cadde, ara sokaktan bu kadar fazla yürüme gerektirse bile tercih edilir. */
    static final int MAIN_STREET_EXTRA_WALK_METERS = 300;

    private StopPointSelector() {
    }

    public static Optional<StopPoint> select(List<RouteGeometryPointDTO> routePath,
                                      List<NoStopRange> ranges,
                                      List<BusStopIndex.BusStop> nearbyBusStops,
                                      double latitude,
                                      double longitude,
                                      int maxWalkMeters) {
        List<NoStopRange> safeRanges = ranges == null ? List.of() : ranges;
        List<NoStopRange> hard = safeRanges.stream().filter(range -> range.kind() == NoStopRange.Kind.NO_STOP).toList();
        List<NoStopRange> blocking = safeRanges.stream().filter(NoStopRange::blocksGeneralStops).toList();

        StopPoint street = bestStreetPoint(routePath, safeRanges, blocking, latitude, longitude, maxWalkMeters);
        StopPoint busStop = bestBusStop(routePath, hard, nearbyBusStops, latitude, longitude, maxWalkMeters);

        if (busStop != null && (street == null || busStop.walkMeters() <= street.walkMeters() + BUS_STOP_EXTRA_WALK_METERS)) {
            return Optional.of(busStop);
        }
        return Optional.ofNullable(street);
    }

    private static StopPoint bestStreetPoint(List<RouteGeometryPointDTO> routePath,
                                             List<NoStopRange> ranges,
                                             List<NoStopRange> blocking,
                                             double latitude,
                                             double longitude,
                                             int maxWalkMeters) {
        RoutePolylineMatch anyAllowed = RoutePolylineMatcher.findNearestPointOutside(routePath, latitude, longitude, blocking);
        if (anyAllowed == null) {
            return null;
        }
        RoutePolylineMatch main = RoutePolylineMatcher.findNearestPointOutside(routePath, latitude, longitude, ranges);
        if (main != null
                && main.distanceMeters() <= maxWalkMeters
                && main.distanceMeters() <= anyAllowed.distanceMeters() + MAIN_STREET_EXTRA_WALK_METERS) {
            return toPoint(main, PointType.MAIN_STREET);
        }
        boolean onSideStreet = ranges.stream()
                .anyMatch(range -> range.kind() == NoStopRange.Kind.SIDE_STREET && range.contains(anyAllowed.offsetMeters()));
        return toPoint(anyAllowed, onSideStreet ? PointType.SIDE_STREET : PointType.MAIN_STREET);
    }

    private static StopPoint bestBusStop(List<RouteGeometryPointDTO> routePath,
                                         List<NoStopRange> hard,
                                         List<BusStopIndex.BusStop> nearbyBusStops,
                                         double latitude,
                                         double longitude,
                                         int maxWalkMeters) {
        if (nearbyBusStops == null || nearbyBusStops.isEmpty()) {
            return null;
        }
        StopPoint best = null;
        for (BusStopIndex.BusStop stop : nearbyBusStops) {
            int walk = (int) Math.round(RoutePolylineMatcher.distanceMeters(latitude, longitude, stop.latitude(), stop.longitude()));
            if (walk > maxWalkMeters || (best != null && walk >= best.walkMeters())) {
                continue;
            }
            SideProjection projection = project(routePath, stop.latitude(), stop.longitude());
            if (projection == null || projection.distanceMeters() > BUS_STOP_MAX_ROAD_DISTANCE_METERS) {
                continue; // durak bu rotanın geçtiği yolda değil
            }
            if (projection.distanceMeters() > BUS_STOP_SIDE_TOLERANCE_METERS && projection.leftOfTravel()) {
                continue; // karşı şeritteki durak: araç oraya yanaşamaz (sağdan trafik)
            }
            double offset = projection.offsetMeters();
            if (hard.stream().anyMatch(range -> range.contains(offset))) {
                continue; // durak kavşak/rampa/köprü üstünde ya da çok yakınında
            }
            best = new StopPoint(stop.latitude(), stop.longitude(), (int) Math.round(offset), walk, PointType.BUS_STOP, stop.name());
        }
        return best;
    }

    private static StopPoint toPoint(RoutePolylineMatch match, PointType type) {
        return new StopPoint(match.latitude(), match.longitude(), match.offsetMeters(), match.distanceMeters(), type, null);
    }

    record SideProjection(double distanceMeters, double offsetMeters, boolean leftOfTravel) {
    }

    /** Noktanın rotaya en yakın izdüşümü; nokta gidiş yönünün solunda mı (sağdan trafikte karşı şerit)? */
    static SideProjection project(List<RouteGeometryPointDTO> routePath, double latitude, double longitude) {
        if (routePath == null || routePath.size() < 2) {
            return null;
        }
        SideProjection best = null;
        double traversed = 0;
        double metersPerDegLat = 111_320.0;
        for (int index = 0; index < routePath.size() - 1; index++) {
            RouteGeometryPointDTO start = routePath.get(index);
            RouteGeometryPointDTO end = routePath.get(index + 1);
            double metersPerDegLng = metersPerDegLat * Math.cos(Math.toRadians((start.getLatitude() + end.getLatitude()) / 2));
            double vx = (end.getLongitude() - start.getLongitude()) * metersPerDegLng;
            double vy = (end.getLatitude() - start.getLatitude()) * metersPerDegLat;
            double length = Math.hypot(vx, vy);
            if (length == 0) {
                continue;
            }
            double wx = (longitude - start.getLongitude()) * metersPerDegLng;
            double wy = (latitude - start.getLatitude()) * metersPerDegLat;
            double t = Math.max(0, Math.min(1, (wx * vx + wy * vy) / (length * length)));
            double distance = Math.hypot(wx - t * vx, wy - t * vy);
            if (best == null || distance < best.distanceMeters()) {
                double cross = vx * wy - vy * wx; // > 0: nokta gidiş yönünün solunda
                best = new SideProjection(distance, traversed + t * length, cross > 0);
            }
            traversed += length;
        }
        return best;
    }
}
