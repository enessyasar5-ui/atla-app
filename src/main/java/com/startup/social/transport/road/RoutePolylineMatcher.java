package com.startup.social.transport.road;

import com.startup.social.dto.RouteGeometryPointDTO;

import java.util.ArrayList;
import java.util.List;

public class RoutePolylineMatcher {

    private static final double METERS_PER_DEGREE_LATITUDE = 111_320.0;

    private RoutePolylineMatcher() {
    }

    public static RoutePolylineMatch findNearestPoint(List<RouteGeometryPointDTO> routePath,
                                                      double latitude,
                                                      double longitude) {
        if (routePath == null || routePath.size() < 2) {
            throw new IllegalArgumentException("Route path must contain at least two points");
        }

        SegmentProjection bestProjection = null;
        double traversedMeters = 0;

        for (int index = 0; index < routePath.size() - 1; index++) {
            RouteGeometryPointDTO start = routePath.get(index);
            RouteGeometryPointDTO end = routePath.get(index + 1);
            double segmentMeters = distanceMeters(
                    start.getLatitude(),
                    start.getLongitude(),
                    end.getLatitude(),
                    end.getLongitude()
            );
            if (segmentMeters == 0) {
                continue;
            }

            SegmentProjection projection = projectToSegment(
                    start,
                    end,
                    latitude,
                    longitude,
                    traversedMeters,
                    segmentMeters
            );
            if (bestProjection == null || projection.distanceMeters() < bestProjection.distanceMeters()) {
                bestProjection = projection;
            }
            traversedMeters += segmentMeters;
        }

        if (bestProjection == null) {
            RouteGeometryPointDTO first = routePath.getFirst();
            return new RoutePolylineMatch(
                    first.getLatitude(),
                    first.getLongitude(),
                    (int) Math.round(distanceMeters(latitude, longitude, first.getLatitude(), first.getLongitude())),
                    0
            );
        }

        return new RoutePolylineMatch(
                bestProjection.latitude(),
                bestProjection.longitude(),
                (int) Math.round(bestProjection.distanceMeters()),
                (int) Math.round(bestProjection.offsetMeters())
        );
    }

    /**
     * findNearestPoint gibi, ama durak konamayan parçaları (otoyol/rampa/hızlı yol) ATLAR: dönen nokta rotanın
     * izinli kısmındaki en yakın noktadır. Ara sokak parçaları burada serbest sayılır (tercih sırası
     * StopPointSelector'ın işi). Yasak aralık yoksa ya da rotanın tamamı yasaksa findNearestPoint ile aynı
     * sonucu verir (eski davranış; yolcu eşleştirmesi bu durumda StopPointSelector ile reddedilir).
     */
    public static RoutePolylineMatch findNearestAllowedPoint(List<RouteGeometryPointDTO> routePath,
                                                             double latitude,
                                                             double longitude,
                                                             List<NoStopRange> noStopRanges) {
        List<NoStopRange> blocking = noStopRanges == null ? List.of()
                : noStopRanges.stream().filter(NoStopRange::blocksGeneralStops).toList();
        if (blocking.isEmpty()) {
            return findNearestPoint(routePath, latitude, longitude);
        }
        RoutePolylineMatch match = findNearestPointOutside(routePath, latitude, longitude, blocking);
        return match != null ? match : findNearestPoint(routePath, latitude, longitude);
    }

    /**
     * Rotanın {@code excluded} aralıkları DIŞINDA kalan kısmındaki en yakın nokta; hiç izinli parça yoksa null.
     */
    static RoutePolylineMatch findNearestPointOutside(List<RouteGeometryPointDTO> routePath,
                                                      double latitude,
                                                      double longitude,
                                                      List<NoStopRange> excluded) {
        if (routePath == null || routePath.size() < 2) {
            throw new IllegalArgumentException("Route path must contain at least two points");
        }

        SegmentProjection bestProjection = null;
        double traversedMeters = 0;

        for (int index = 0; index < routePath.size() - 1; index++) {
            RouteGeometryPointDTO start = routePath.get(index);
            RouteGeometryPointDTO end = routePath.get(index + 1);
            double segmentMeters = distanceMeters(start.getLatitude(), start.getLongitude(), end.getLatitude(), end.getLongitude());
            if (segmentMeters == 0) {
                continue;
            }

            // Bu segmentin [0..1] oranı cinsinden izinli alt parçaları
            for (double[] allowed : allowedRatios(traversedMeters, segmentMeters, excluded)) {
                SegmentProjection projection = projectToSegment(
                        start, end, latitude, longitude, traversedMeters, segmentMeters, allowed[0], allowed[1]);
                if (bestProjection == null || projection.distanceMeters() < bestProjection.distanceMeters()) {
                    bestProjection = projection;
                }
            }
            traversedMeters += segmentMeters;
        }

        if (bestProjection == null) {
            return null;
        }
        return new RoutePolylineMatch(
                bestProjection.latitude(),
                bestProjection.longitude(),
                (int) Math.round(bestProjection.distanceMeters()),
                (int) Math.round(bestProjection.offsetMeters())
        );
    }

    /** [segmentStart, segmentStart+segmentLength] aralığından yasak aralıkları çıkarır, kalanları oran olarak döner. */
    private static List<double[]> allowedRatios(double segmentStart, double segmentLength, List<NoStopRange> ranges) {
        List<double[]> allowed = new ArrayList<>();
        allowed.add(new double[]{segmentStart, segmentStart + segmentLength});
        for (NoStopRange range : ranges) {
            List<double[]> next = new ArrayList<>();
            for (double[] part : allowed) {
                if (range.endMeters() <= part[0] || range.startMeters() >= part[1]) {
                    next.add(part); // çakışma yok
                    continue;
                }
                if (range.startMeters() > part[0]) {
                    next.add(new double[]{part[0], range.startMeters()});
                }
                if (range.endMeters() < part[1]) {
                    next.add(new double[]{range.endMeters(), part[1]});
                }
            }
            allowed = next;
        }
        List<double[]> ratios = new ArrayList<>();
        for (double[] part : allowed) {
            ratios.add(new double[]{(part[0] - segmentStart) / segmentLength, (part[1] - segmentStart) / segmentLength});
        }
        return ratios;
    }

    public static double distanceMeters(double startLatitude,
                                        double startLongitude,
                                        double endLatitude,
                                        double endLongitude) {
        double meanLatitude = Math.toRadians((startLatitude + endLatitude) / 2.0);
        double metersPerDegreeLongitude = METERS_PER_DEGREE_LATITUDE * Math.cos(meanLatitude);
        double deltaX = (endLongitude - startLongitude) * metersPerDegreeLongitude;
        double deltaY = (endLatitude - startLatitude) * METERS_PER_DEGREE_LATITUDE;
        return Math.hypot(deltaX, deltaY);
    }

    private static SegmentProjection projectToSegment(RouteGeometryPointDTO start,
                                                      RouteGeometryPointDTO end,
                                                      double latitude,
                                                      double longitude,
                                                      double traversedMeters,
                                                      double segmentMeters) {
        return projectToSegment(start, end, latitude, longitude, traversedMeters, segmentMeters, 0, 1);
    }

    /** Noktayı segmentin yalnız [minRatio, maxRatio] kısmına izdüşürür. */
    private static SegmentProjection projectToSegment(RouteGeometryPointDTO start,
                                                      RouteGeometryPointDTO end,
                                                      double latitude,
                                                      double longitude,
                                                      double traversedMeters,
                                                      double segmentMeters,
                                                      double minRatio,
                                                      double maxRatio) {
        double referenceLatitude = Math.toRadians((start.getLatitude() + end.getLatitude() + latitude) / 3.0);
        double metersPerDegreeLongitude = METERS_PER_DEGREE_LATITUDE * Math.cos(referenceLatitude);

        double segmentX = (end.getLongitude() - start.getLongitude()) * metersPerDegreeLongitude;
        double segmentY = (end.getLatitude() - start.getLatitude()) * METERS_PER_DEGREE_LATITUDE;
        double pointX = (longitude - start.getLongitude()) * metersPerDegreeLongitude;
        double pointY = (latitude - start.getLatitude()) * METERS_PER_DEGREE_LATITUDE;

        double segmentLengthSquared = segmentX * segmentX + segmentY * segmentY;
        double ratio = segmentLengthSquared == 0
                ? 0
                : Math.max(minRatio, Math.min(maxRatio, (pointX * segmentX + pointY * segmentY) / segmentLengthSquared));
        if (segmentLengthSquared == 0) {
            ratio = minRatio;
        }

        double projectedLatitude = start.getLatitude() + (end.getLatitude() - start.getLatitude()) * ratio;
        double projectedLongitude = start.getLongitude() + (end.getLongitude() - start.getLongitude()) * ratio;
        double distanceMeters = distanceMeters(latitude, longitude, projectedLatitude, projectedLongitude);

        return new SegmentProjection(
                projectedLatitude,
                projectedLongitude,
                distanceMeters,
                traversedMeters + segmentMeters * ratio
        );
    }

    private record SegmentProjection(
            double latitude,
            double longitude,
            double distanceMeters,
            double offsetMeters
    ) {
    }
}
