package com.startup.social.transport.road;

import com.startup.social.dto.RouteGeometryPointDTO;

import java.util.List;

/**
 * Yolcunun kendi seçtiği noktada durulabilir mi? Uygulamanın kendi seçiminden (StopPointSelector) farkı:
 * türü belli olmayan yolda "hayır" demez, kararı uyarıyla yolcuya bırakır. Yasak yer yine yasaktır.
 */
public record OwnStop(Verdict verdict, Reason reason, double latitude, double longitude, int offsetMeters, int walkMeters) {

    public enum Verdict { ALLOWED, DOUBTFUL, FORBIDDEN }

    public enum Reason {
        /** Otoyol, rampa, köprü, tünel, kavşak ya da sürücülerin bildirdiği yer. */
        NO_STOP,
        /** Hızlı yol: yalnızca otobüs durağında durulur. */
        FAST_ROAD,
        /** Yolun türü belli değil ya da yer yer hızlı (Altınyol). */
        UNCLEAR_ROAD,
        /** Gece ara sokakta beklemek. */
        NIGHT_SIDE_STREET,
        /** Sürücü bu noktadan geçmiyor. */
        NOT_ON_ROUTE
    }

    /** Harita iğnesi yolun tam üstünde olmaz: kaldırım, geniş yol, parmak payı. */
    static final int MAX_DISTANCE_FROM_ROUTE_METERS = 60;

    public static OwnStop check(List<RouteGeometryPointDTO> routePath, List<NoStopRange> ranges, double latitude, double longitude) {
        RoutePolylineMatch point = RoutePolylineMatcher.findNearestPoint(routePath, latitude, longitude);
        if (point.distanceMeters() > MAX_DISTANCE_FROM_ROUTE_METERS) {
            return at(point, Verdict.FORBIDDEN, Reason.NOT_ON_ROUTE);
        }
        NoStopRange.Kind strictest = ranges.stream()
                .filter(range -> range.contains(point.offsetMeters()))
                .map(NoStopRange::kind)
                .min(Enum::compareTo)
                .orElse(NoStopRange.Kind.SIDE_STREET);
        return switch (strictest) {
            case NO_STOP -> at(point, Verdict.FORBIDDEN, Reason.NO_STOP);
            case BUS_STOP_ONLY -> at(point, Verdict.FORBIDDEN, Reason.FAST_ROAD);
            case DOUBTFUL -> at(point, Verdict.DOUBTFUL, Reason.UNCLEAR_ROAD);
            case NIGHT_SIDE_STREET -> at(point, Verdict.DOUBTFUL, Reason.NIGHT_SIDE_STREET);
            case SIDE_STREET -> at(point, Verdict.ALLOWED, null);
        };
    }

    /** Yönetici bu yer için yapılan itirazı haklı buldu. */
    public OwnStop approved() {
        return new OwnStop(Verdict.ALLOWED, null, latitude, longitude, offsetMeters, walkMeters);
    }

    /** Yolun türüyle ilgili bir "hayır" mı? (Rotanın geçmediği yere itiraz edilemez.) */
    public boolean disputable() {
        return verdict == Verdict.FORBIDDEN && reason != Reason.NOT_ON_ROUTE;
    }

    private static OwnStop at(RoutePolylineMatch point, Verdict verdict, Reason reason) {
        return new OwnStop(verdict, reason, point.latitude(), point.longitude(), point.offsetMeters(), point.distanceMeters());
    }
}
