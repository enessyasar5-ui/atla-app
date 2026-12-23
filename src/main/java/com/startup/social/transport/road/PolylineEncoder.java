package com.startup.social.transport.road;

import com.startup.social.dto.RouteGeometryPointDTO;

import java.util.List;

/** Yol çizgisini Google'ın kısa yazısına çevirir (Encoded Polyline Algorithm). */
public final class PolylineEncoder {

    private PolylineEncoder() {
    }

    public static String encode(List<RouteGeometryPointDTO> path) {
        StringBuilder text = new StringBuilder();
        long latitude = 0;
        long longitude = 0;
        for (RouteGeometryPointDTO point : path) {
            long nextLatitude = Math.round(point.getLatitude() * 1E5);
            long nextLongitude = Math.round(point.getLongitude() * 1E5);
            append(text, nextLatitude - latitude);
            append(text, nextLongitude - longitude);
            latitude = nextLatitude;
            longitude = nextLongitude;
        }
        return text.toString();
    }

    private static void append(StringBuilder text, long difference) {
        long value = difference < 0 ? ~(difference << 1) : difference << 1;
        while (value >= 0x20) {
            text.append((char) ((0x20 | (value & 0x1f)) + 63));
            value >>= 5;
        }
        text.append((char) (value + 63));
    }
}
