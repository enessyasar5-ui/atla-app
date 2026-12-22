package com.startup.social.transport.offer;

import com.startup.social.dto.RouteGeometryPointDTO;
import com.startup.social.entity.CompanyMembership;
import com.startup.social.entity.ContextType;
import com.startup.social.entity.VirtualStop;
import com.startup.social.transport.road.RouteGeometryResult;
import com.startup.social.transport.road.RouteGeometryService;
import com.startup.social.transport.road.RoutePolylineMatch;
import com.startup.social.transport.road.RoutePolylineMatcher;
import com.startup.social.transport.stop.Stops;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/** Sürücüye sunulan yol seçenekleri: Google'ın sırası korunur, her yolun geçtiği duraklar sayılır. */
@Component
class RouteCandidates {

    private static final int STOP_COVERAGE_METERS = 450;

    private final RouteGeometryService geometry;
    private final Stops stops;

    RouteCandidates(RouteGeometryService geometry, Stops stops) {
        this.geometry = geometry;
        this.stops = stops;
    }

    List<RouteCandidateResult> find(ContextType context,
                                                            Optional<CompanyMembership> membership,
                                                            VirtualStop originStop,
                                                            VirtualStop destinationStop) {
        List<VirtualStop> between = stops.between(context, membership, originStop, destinationStop);
        List<RouteGeometryResult> geometries = geometry.computeRouteCandidates(originStop, destinationStop, List.of());
        List<RouteCandidateResult> candidates = new ArrayList<>();

        // Sıra Google'ın sırası: ilk rota Google'ın önerisi (Google Maps'teki gibi varsayılan),
        // sonrakiler alternatif. Durak sayısına göre yeniden SIRALAMIYORUZ; sürücü her rotanın
        // durak sayısını haritada ve listede görüp kendisi seçer.
        for (int index = 0; index < geometries.size(); index += 1) {
            RouteGeometryResult option = geometries.get(index);
            candidates.add(scoreRouteCandidate(option, between, index));
        }
        return candidates;
    }

    private RouteCandidateResult scoreRouteCandidate(RouteGeometryResult geometry,
                                                     List<VirtualStop> stops,
                                                     int index) {
        List<Long> coveredStopIds = new ArrayList<>();
        List<String> coveredStopNames = new ArrayList<>();
        List<RouteGeometryPointDTO> routePath = geometry.routePath() == null ? List.of() : geometry.routePath();

        if (routePath.size() >= 2) {
            for (VirtualStop stop : stops) {
                // Otoyolun yanındaki ama otoyoldan ulaşılamayan duraklar "kapsanan" sayılmasın
                RoutePolylineMatch match = RoutePolylineMatcher.findNearestAllowedPoint(
                        routePath,
                        stop.getLatitude(),
                        stop.getLongitude(),
                        geometry.noStopRanges()
                );
                if (match.distanceMeters() <= STOP_COVERAGE_METERS) {
                    if (stop.getId() != null) {
                        coveredStopIds.add(stop.getId());
                    }
                    coveredStopNames.add(stop.getName());
                }
            }
        }

        return new RouteCandidateResult(
                candidateKey(geometry),
                candidateLabel(geometry, index),
                geometry,
                coveredStopNames.size(),
                coveredStopIds,
                coveredStopNames,
                candidateWarning(coveredStopNames.size()),
                index == 0 && !"LOCAL_ROUTE_FALLBACK".equals(geometry.provider())
        );
    }

    private String candidateKey(RouteGeometryResult geometry) {
        String source = geometry.provider() == null ? "" : geometry.provider();
        String polyline = geometry.encodedPolyline() == null ? "" : geometry.encodedPolyline();
        String rawKey = source + "|" + (polyline.isBlank() ? routePathSignature(geometry.routePath()) : polyline);
        return UUID.nameUUIDFromBytes(rawKey.getBytes(StandardCharsets.UTF_8)).toString();
    }

    private String routePathSignature(List<RouteGeometryPointDTO> routePath) {
        if (routePath == null || routePath.isEmpty()) {
            return "";
        }
        RouteGeometryPointDTO first = routePath.getFirst();
        RouteGeometryPointDTO middle = routePath.get(routePath.size() / 2);
        RouteGeometryPointDTO last = routePath.getLast();
        return roundedRoutePoint(first) + "|" + roundedRoutePoint(middle) + "|" + roundedRoutePoint(last);
    }

    private String roundedRoutePoint(RouteGeometryPointDTO point) {
        return String.format(Locale.ROOT, "%.5f,%.5f", point.getLatitude(), point.getLongitude());
    }

    private String candidateLabel(RouteGeometryResult geometry, int index) {
        if (index == 0) {
            return "Onerilen rota";
        }
        if ("GOOGLE_ROUTES_AVOID_HIGHWAYS".equals(geometry.provider())) {
            return "Otobandan kacan alternatif";
        }
        return "Alternatif " + index;
    }

    private String candidateWarning(int coveredStopCount) {
        if (coveredStopCount <= 0) {
            return "Durak kapsami yok; otoban agirlikli olabilir.";
        }
        if (coveredStopCount < 2) {
            return "Durak kapsami zayif; surucu isterse secebilir.";
        }
        return null;
    }
}
