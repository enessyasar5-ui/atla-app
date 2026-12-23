package com.startup.social.transport.offer;

import com.startup.social.dto.RouteGeometryPointDTO;
import com.startup.social.entity.DriverProfile;
import com.startup.social.entity.RouteOffer;
import com.startup.social.entity.User;
import com.startup.social.entity.VirtualStop;
import com.startup.social.transport.road.BusStopIndex;
import com.startup.social.transport.road.NoStopRange;
import com.startup.social.transport.road.PolylineEncoder;
import com.startup.social.transport.road.RoutePolylineMatcher;
import com.startup.social.transport.shared.People;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/** Kim rotanın neresini görür: sürücü ve onayladığı yolcu her şeyi, diğerleri evin yalnızca semtini. */
@Component
class RouteViews {

    private static final int SAME_PLACE_METERS = 250;
    private static final int NAME_RADIUS_METERS = 1_500;
    private static final Locale TURKISH = Locale.of("tr", "TR");

    private final RoutePath path;
    private final People people;
    private final BusStopIndex busStops;

    RouteViews(RoutePath path, People people, BusStopIndex busStops) {
        this.path = path;
        this.people = people;
        this.busStops = busStops;
    }

    RouteView exact(RouteOffer route) {
        return new RouteView(new RouteView.Ends(exact(route.getOriginStop()), exact(route.getDestinationStop())),
                path.path(route), route.getRouteEncodedPolyline(), route.getRouteDistanceMeters(),
                route.getRouteDurationSeconds(), path.noStopRanges(route));
    }

    RouteView.Ends publicEnds(RouteOffer route) {
        return new RouteView.Ends(
                isHome(route, route.getOriginStop(), false) ? area(route.getOriginStop()) : exact(route.getOriginStop()),
                isHome(route, route.getDestinationStop(), true) ? area(route.getDestinationStop()) : exact(route.getDestinationStop()));
    }

    RouteView forOthers(RouteOffer route) {
        List<RouteGeometryPointDTO> full = path.pathForMatching(route);
        RouteView.Ends ends = publicEnds(route);
        if (!ends.hidden()) {
            return new RouteView(ends, full, route.getRouteEncodedPolyline(), route.getRouteDistanceMeters(),
                    route.getRouteDurationSeconds(), path.noStopRanges(route));
        }
        List<RouteGeometryPointDTO> visible = full;
        double shift = 0;
        if (ends.origin().hidden() && !visible.isEmpty()) {
            visible = areaOf(route.getOriginStop(), full.getFirst()).pathAfter(visible);
            shift = length(full) - length(visible);
        }
        if (ends.destination().hidden() && !visible.isEmpty()) {
            visible = areaOf(route.getDestinationStop(), full.getLast()).pathAfter(visible.reversed()).reversed();
        }
        if (visible.size() < 2) {
            visible = List.of();
        }
        return new RouteView(ends, visible, visible.isEmpty() ? null : PolylineEncoder.encode(visible),
                rounded(route.getRouteDistanceMeters(), 1_000), rounded(route.getRouteDurationSeconds(), 300),
                shifted(path.noStopRanges(route), shift));
    }

    /**
     * Haritadan seçilen nokta (geçici durak) gizlenir: çoğu zaman evdir. Açık kalanlar: ortak duraklar,
     * etkinliğin yeri ve sürücünün kayıtlı iş yeri, çünkü yolcular da oraya gidiyor.
     */
    private boolean isHome(RouteOffer route, VirtualStop stop, boolean destination) {
        if (!stop.isTemporaryStop() || (destination && route.getEvent() != null)) {
            return false;
        }
        User driver = route.getDriver();
        DriverProfile profile = people.driverProfile(driver.getId()).orElse(null);
        if (near(stop, driver.getHomeLatitude(), driver.getHomeLongitude())
                || (profile != null && near(stop, profile.getHomeLatitude(), profile.getHomeLongitude()))) {
            return true;
        }
        return !near(stop, driver.getWorkLatitude(), driver.getWorkLongitude())
                && (profile == null || !near(stop, profile.getWorkLatitude(), profile.getWorkLongitude()));
    }

    private static boolean near(VirtualStop stop, Double latitude, Double longitude) {
        return latitude != null && longitude != null
                && RoutePolylineMatcher.distanceMeters(stop.getLatitude(), stop.getLongitude(), latitude, longitude) <= SAME_PLACE_METERS;
    }

    private static RouteView.Place exact(VirtualStop stop) {
        return new RouteView.Place(stop.getId(), stop.getName(), stop.getLatitude(), stop.getLongitude(), false);
    }

    private RouteView.Place area(VirtualStop stop) {
        HomeArea area = areaOf(stop, null);
        return new RouteView.Place(null, areaName(area.centerLatitude(), area.centerLongitude()),
                area.centerLatitude(), area.centerLongitude(), true);
    }

    private static HomeArea areaOf(VirtualStop stop, RouteGeometryPointDTO roadEnd) {
        return HomeArea.around(stop.getLatitude(), stop.getLongitude(), roadEnd);
    }

    /** "Karşıyaka, Bostanlı İskele çevresi": kutunun ortasına (eve değil) en yakın otobüs durağından. */
    private String areaName(double latitude, double longitude) {
        return busStops.within(latitude, longitude, NAME_RADIUS_METERS).stream()
                .min(Comparator.comparingDouble(stop -> RoutePolylineMatcher.distanceMeters(latitude, longitude, stop.latitude(), stop.longitude())))
                .map(stop -> (stop.district().isBlank() ? "" : title(stop.district()) + ", ") + stop.name() + " çevresi")
                .orElse("Sürücünün semti");
    }

    private static String title(String text) {
        return Arrays.stream(text.trim().split("\\s+"))
                .map(word -> word.substring(0, 1).toUpperCase(TURKISH) + word.substring(1).toLowerCase(TURKISH))
                .collect(Collectors.joining(" "));
    }

    private static List<NoStopRange> shifted(List<NoStopRange> ranges, double meters) {
        return ranges.stream()
                .filter(range -> range.endMeters() > meters)
                .map(range -> new NoStopRange(range.startMeters() - meters, range.endMeters() - meters, range.kind()))
                .toList();
    }

    /** Tam mesafe verilirse, görünen çizgiyle farkından eve kaç metre kaldığı hesaplanır. */
    private static Integer rounded(Integer value, int step) {
        return value == null ? null : Integer.valueOf(Math.max(step, Math.round((float) value / step) * step));
    }

    private static double length(List<RouteGeometryPointDTO> path) {
        double length = 0;
        for (int i = 1; i < path.size(); i++) {
            length += RoutePolylineMatcher.distanceMeters(path.get(i - 1).getLatitude(), path.get(i - 1).getLongitude(),
                    path.get(i).getLatitude(), path.get(i).getLongitude());
        }
        return length;
    }
}
