package com.startup.social.transport.offer;

import com.startup.social.dto.RouteGeometryPointDTO;
import com.startup.social.transport.road.RoutePolylineMatcher;

import java.util.ArrayList;
import java.util.List;

/**
 * Evin yerine gösterilen kutu (yaklaşık 550 x 430 m, çizgi için biraz daha geniş).
 * Kutu sabit bir haritaya göre seçilir, evin çevresine çizilmez: ortası da kenarı da evi ele vermez,
 * aynı evden yapılan yüz ayrı yolculuk aynı kutuyu gösterir.
 */
record HomeArea(double south, double west, double north, double east, double centerLatitude, double centerLongitude) {

    private static final double CELL_DEGREES = 0.005;
    /** Yaklaşık 110 m: kutunun kenarındaki bir evin sokağı da çizgide görünmesin. */
    private static final double MARGIN_DEGREES = 0.001;
    /** Yolun ilk noktası evin biraz ötesindeki sokaktadır; bundan uzaksa evle ilgisi yoktur. */
    private static final int DOOR_TO_ROAD_METERS = 500;

    static HomeArea around(double latitude, double longitude, RouteGeometryPointDTO roadEnd) {
        double south = cell(latitude);
        double west = cell(longitude);
        double north = south + CELL_DEGREES;
        double east = west + CELL_DEGREES;
        double centerLatitude = south + CELL_DEGREES / 2;
        double centerLongitude = west + CELL_DEGREES / 2;
        if (roadEnd != null && RoutePolylineMatcher.distanceMeters(latitude, longitude,
                roadEnd.getLatitude(), roadEnd.getLongitude()) <= DOOR_TO_ROAD_METERS) {
            south = Math.min(south, cell(roadEnd.getLatitude()));
            west = Math.min(west, cell(roadEnd.getLongitude()));
            north = Math.max(north, cell(roadEnd.getLatitude()) + CELL_DEGREES);
            east = Math.max(east, cell(roadEnd.getLongitude()) + CELL_DEGREES);
        }
        return new HomeArea(south - MARGIN_DEGREES, west - MARGIN_DEGREES, north + MARGIN_DEGREES, east + MARGIN_DEGREES,
                centerLatitude, centerLongitude);
    }

    /** Yolun, kutudan ilk çıktığı yerden sonrası. Yol kutudan hiç çıkmıyorsa boş liste. */
    List<RouteGeometryPointDTO> pathAfter(List<RouteGeometryPointDTO> path) {
        int firstOutside = 0;
        while (firstOutside < path.size() && contains(path.get(firstOutside))) {
            firstOutside++;
        }
        if (firstOutside == path.size()) {
            return List.of();
        }
        if (firstOutside == 0) {
            return path;
        }
        List<RouteGeometryPointDTO> visible = new ArrayList<>();
        visible.add(exit(path.get(firstOutside - 1), path.get(firstOutside)));
        visible.addAll(path.subList(firstOutside, path.size()));
        return visible;
    }

    private boolean contains(RouteGeometryPointDTO point) {
        return point.getLatitude() >= south && point.getLatitude() <= north
                && point.getLongitude() >= west && point.getLongitude() <= east;
    }

    private RouteGeometryPointDTO exit(RouteGeometryPointDTO inside, RouteGeometryPointDTO outside) {
        double in = 0;
        double out = 1;
        for (int step = 0; step < 30; step++) {
            double middle = (in + out) / 2;
            if (contains(between(inside, outside, middle))) {
                in = middle;
            } else {
                out = middle;
            }
        }
        return between(inside, outside, out);
    }

    private static RouteGeometryPointDTO between(RouteGeometryPointDTO from, RouteGeometryPointDTO to, double part) {
        return new RouteGeometryPointDTO(from.getLatitude() + (to.getLatitude() - from.getLatitude()) * part,
                from.getLongitude() + (to.getLongitude() - from.getLongitude()) * part);
    }

    private static double cell(double degrees) {
        return Math.floor(degrees / CELL_DEGREES) * CELL_DEGREES;
    }
}
