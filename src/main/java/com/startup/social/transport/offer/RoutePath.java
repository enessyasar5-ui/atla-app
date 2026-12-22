package com.startup.social.transport.offer;

import com.startup.social.dto.RouteGeometryPointDTO;
import com.startup.social.entity.CompanyMembership;
import com.startup.social.entity.ContextType;
import com.startup.social.entity.RouteOffer;
import com.startup.social.entity.VirtualStop;
import com.startup.social.repository.RouteOfferRepository;
import com.startup.social.transport.road.NoStopRange;
import com.startup.social.transport.road.RoadRules;
import com.startup.social.transport.road.RouteGeometryResult;
import com.startup.social.transport.road.RouteGeometryService;
import com.startup.social.transport.road.RoutePolylineMatch;
import com.startup.social.transport.road.RoutePolylineMatcher;
import com.startup.social.transport.road.RouteSimilarity;
import com.startup.social.transport.road.RouteStep;
import com.startup.social.transport.shared.People;
import com.startup.social.transport.stop.Stops;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

/** Bir ilanın yolu: hesaplama, saklama (JSON), onaylı yolculara göre yeniden çizme ve durulamayan parçalar. */
@Component
class RoutePath {

    private static final TypeReference<List<RouteGeometryPointDTO>> PATH_TYPE = new TypeReference<>() {
    };
    private static final TypeReference<List<NoStopRange>> NO_STOP_RANGES_TYPE = new TypeReference<>() {
    };
    private static final TypeReference<List<RouteStep>> STEPS_TYPE = new TypeReference<>() {
    };
    private static final TypeReference<List<Long>> LONG_LIST_TYPE = new TypeReference<>() {
    };

    private final RouteOfferRepository routes;
    private final RouteGeometryService geometry;
    private final RouteCandidates candidates;
    private final RouteBookings bookings;
    private final People people;
    private final RoadRules roadRules;
    private final ObjectMapper json;

    RoutePath(RouteOfferRepository routes, RouteGeometryService geometry, RouteCandidates candidates,
              RouteBookings bookings, People people, RoadRules roadRules, ObjectMapper json) {
        this.routes = routes;
        this.geometry = geometry;
        this.candidates = candidates;
        this.bookings = bookings;
        this.people = people;
        this.roadRules = roadRules;
        this.json = json;
    }

    void ensure(RouteOffer routeOffer) {
        if (routeOffer.getRouteEncodedPolyline() != null && !routeOffer.getRouteEncodedPolyline().isBlank()) {
            backfillRouteSteps(routeOffer);
            if (approvedPickupsAreOffRoute(routeOffer)) {
                redraw(routeOffer, true);
            }
            return;
        }

        Optional<CompanyMembership> membership = routeOffer.getContext() == ContextType.COMPANY
                ? people.membership(routeOffer.getDriver())
                : Optional.empty();
        List<RouteCandidateResult> options = candidates.find(
                routeOffer.getContext(),
                membership,
                routeOffer.getOriginStop(),
                routeOffer.getDestinationStop()
        );
        if (options.isEmpty()) {
            applyDirect(routeOffer);
        } else {
            apply(routeOffer, options.getFirst());
        }
        RouteOffer savedRouteOffer = routes.save(routeOffer);
        redraw(savedRouteOffer, false);
    }

    /** Seçenek sunmadan doğrudan yol (seçenek bulunamadığında ya da sürücü seçmediğinde). */
    void applyDirect(RouteOffer routeOffer) {
        apply(routeOffer, geometry.computeRoute(routeOffer.getOriginStop(), routeOffer.getDestinationStop(), List.of()));
        routeOffer.setCoveredStopCount(0);
        routeOffer.setCoveredStopIdsJson(writeLongList(List.of()));
        routeOffer.setRouteCandidateSource(routeOffer.getRoutingProvider());
        routeOffer.setRouteCandidateWarning(null);
    }

    void apply(RouteOffer routeOffer, RouteCandidateResult candidate) {
        apply(routeOffer, candidate.geometry());
        routeOffer.setCoveredStopCount(candidate.coveredStopCount());
        routeOffer.setCoveredStopIdsJson(writeLongList(candidate.coveredStopIds()));
        routeOffer.setRouteCandidateSource(candidate.geometry().provider());
        routeOffer.setRouteCandidateWarning(candidate.warning());
    }

    private void apply(RouteOffer routeOffer, RouteGeometryResult routeGeometry) {
        routeOffer.setRouteEncodedPolyline(routeGeometry.encodedPolyline());
        routeOffer.setRoutePathJson(writeRoutePath(routeGeometry.routePath()));
        routeOffer.setNoStopRangesJson(writeNoStopRanges(routeGeometry.noStopRanges()));
        routeOffer.setRouteStepsJson(writeRouteSteps(routeGeometry.steps()));
        routeOffer.setRouteDistanceMeters(routeGeometry.distanceMeters());
        routeOffer.setRouteDurationSeconds(routeGeometry.durationSeconds());
        routeOffer.setRoutingProvider(routeGeometry.provider());
        routeOffer.setRoutingComputedAt(LocalDateTime.now());
    }

    RouteOffer redraw(RouteOffer routeOffer, boolean recomputeWhenNoApprovedStops) {
        if (routeOffer.getId() == null) {
            return routeOffer;
        }

        List<RouteBookings.ApprovedPickup> approvedPickups = bookings.approvedPickups(routeOffer.getId());
        if (approvedPickups.isEmpty() && !recomputeWhenNoApprovedStops) {
            return routeOffer;
        }

        List<VirtualStop> waypoints = approvedPickups
                .stream()
                .map(RouteBookings.ApprovedPickup::stop)
                .filter(Objects::nonNull)
                .filter(stop -> !Stops.same(stop, routeOffer.getOriginStop()))
                .filter(stop -> !Stops.same(stop, routeOffer.getDestinationStop()))
                .collect(Collectors.collectingAndThen(
                        Collectors.toMap(
                                RoutePath::stopIdentity,
                                stop -> stop,
                                (existing, ignored) -> existing,
                                LinkedHashMap::new
                        ),
                        map -> new ArrayList<>(map.values())
                ));

        RouteGeometryResult result = geometry.computeRoute(
                routeOffer.getOriginStop(),
                routeOffer.getDestinationStop(),
                waypoints
        );
        apply(routeOffer, result);

        if (!waypoints.isEmpty()) {
            routeOffer.setRouteCandidateSource(result.provider() + "_APPROVED_WAYPOINTS");
            routeOffer.setRouteCandidateWarning(null);
        }

        bookings.routeRedrawn(routeOffer.getId(), result.routePath(), result.noStopRanges());
        return routes.save(routeOffer);
    }

    private boolean approvedPickupsAreOffRoute(RouteOffer routeOffer) {
        if (routeOffer.getId() == null) {
            return false;
        }

        List<RouteGeometryPointDTO> routePath = path(routeOffer);
        if (routePath.size() < 2) {
            return true;
        }

        Integer routeDistanceMeters = routeOffer.getRouteDistanceMeters();
        List<NoStopRange> noStopRanges = noStopRanges(routeOffer);
        return bookings.approvedPickups(routeOffer.getId())
                .stream()
                .anyMatch(pickup -> {
                    if (routeDistanceMeters != null
                            && pickup.offsetMeters() != null
                            && pickup.offsetMeters() > routeDistanceMeters + 250) {
                        return true;
                    }
                    if (pickup.stop() == null) {
                        return false;
                    }
                    if (pickup.chosenByPassenger()) {
                        return false; // rota zaten bu noktadan geçiyor; "en yakın izinli yer" ile kıyaslamak her seferinde yeniden çizdirirdi
                    }
                    RoutePolylineMatch pickupMatch = RoutePolylineMatcher.findNearestAllowedPoint(
                            routePath,
                            pickup.stop().getLatitude(),
                            pickup.stop().getLongitude(),
                            noStopRanges
                    );
                    return RoutePolylineMatcher.distanceMeters(
                            pickup.stop().getLatitude(),
                            pickup.stop().getLongitude(),
                            pickupMatch.latitude(),
                            pickupMatch.longitude()
                    ) > 250;
                });
    }

    List<RouteGeometryPointDTO> pathForMatching(RouteOffer routeOffer) {
        List<RouteGeometryPointDTO> routePath = path(routeOffer);
        if (routePath.size() >= 2) {
            return routePath;
        }

        RouteGeometryResult result = geometry.computeRoute(
                routeOffer.getOriginStop(),
                routeOffer.getDestinationStop(),
                List.of()
        );
        apply(routeOffer, result);
        routes.save(routeOffer);
        return result.routePath() == null ? List.of() : result.routePath();
    }

    List<RouteGeometryPointDTO> path(RouteOffer routeOffer) {
        if (routeOffer.getRoutePathJson() == null || routeOffer.getRoutePathJson().isBlank()) {
            return List.of();
        }

        try {
            List<RouteGeometryPointDTO> routePath = json.readValue(routeOffer.getRoutePathJson(), PATH_TYPE);
            return routePath == null ? List.of() : routePath;
        } catch (Exception exception) {
            return List.of();
        }
    }

    List<NoStopRange> noStopRanges(RouteOffer routeOffer) {
        // Adımlar saklıysa güncel kurallarla yeniden sınıflandır (kural değişikliği eski rotalara da uygulanır).
        List<RouteStep> steps = readRouteSteps(routeOffer);
        if (!steps.isEmpty()) {
            return roadRules.ranges(steps, steps.getLast().endMeters());
        }
        if ("[]".equals(routeOffer.getRouteStepsJson())) {
            // Eski rota, adımları bulunamadı: yolun tipini bilmiyoruz → güvenli taraf, yalnızca ESHOT duraklarında dur.
            List<NoStopRange> legacy = new ArrayList<>(readLegacyNoStopRanges(routeOffer));
            legacy.add(new NoStopRange(0, routePathLengthMeters(path(routeOffer)) + 1, NoStopRange.Kind.BUS_STOP_ONLY));
            return legacy;
        }
        return readLegacyNoStopRanges(routeOffer);
    }

    List<Long> coveredStopIds(RouteOffer routeOffer) {
        if (routeOffer.getCoveredStopIdsJson() == null || routeOffer.getCoveredStopIdsJson().isBlank()) {
            return List.of();
        }

        try {
            List<Long> values = json.readValue(routeOffer.getCoveredStopIdsJson(), LONG_LIST_TYPE);
            return values == null ? List.of() : values;
        } catch (Exception exception) {
            return List.of();
        }
    }

    /**
     * Adımları saklanmadan önce oluşturulmuş (eski) Google rotası: aynı yolu Google'dan bir kez daha iste,
     * çizgi aynıysa yalnızca adımlarını al (rotanın kendisi değişmez). Bulunamazsa "[]" yazılır, tekrar denenmez.
     */
    private void backfillRouteSteps(RouteOffer routeOffer) {
        if (routeOffer.getRouteStepsJson() != null
                || routeOffer.getRoutingProvider() == null
                || !routeOffer.getRoutingProvider().startsWith("GOOGLE")
                || routeOffer.getOriginStop() == null
                || routeOffer.getDestinationStop() == null) {
            return;
        }
        List<RouteGeometryPointDTO> currentPath = path(routeOffer);
        List<RouteStep> steps = List.of();
        try {
            for (RouteGeometryResult candidate : geometry.computeRouteCandidates(
                    routeOffer.getOriginStop(), routeOffer.getDestinationStop(), List.of())) {
                if (!candidate.steps().isEmpty() && RouteSimilarity.isSameRoute(currentPath, candidate.routePath())) {
                    steps = candidate.steps();
                    break;
                }
            }
        } catch (RuntimeException exception) {
            return; // ağ hatası: bir sonraki açılışta tekrar denenir
        }
        routeOffer.setRouteStepsJson(writeRouteSteps(steps));
        routes.save(routeOffer);
    }

    private static String stopIdentity(VirtualStop stop) {
        if (stop.getId() != null) {
            return "id:" + stop.getId();
        }
        return "coord:" + stop.getLatitude() + "," + stop.getLongitude();
    }

    private static double routePathLengthMeters(List<RouteGeometryPointDTO> path) {
        double length = 0;
        for (int index = 0; index < path.size() - 1; index++) {
            length += RoutePolylineMatcher.distanceMeters(path.get(index).getLatitude(), path.get(index).getLongitude(),
                    path.get(index + 1).getLatitude(), path.get(index + 1).getLongitude());
        }
        return length;
    }

    private List<NoStopRange> readLegacyNoStopRanges(RouteOffer routeOffer) {
        if (routeOffer.getNoStopRangesJson() == null || routeOffer.getNoStopRangesJson().isBlank()) {
            return List.of();
        }
        try {
            List<NoStopRange> ranges = json.readValue(routeOffer.getNoStopRangesJson(), NO_STOP_RANGES_TYPE);
            return ranges == null ? List.of() : ranges;
        } catch (Exception exception) {
            return List.of();
        }
    }

    private List<RouteStep> readRouteSteps(RouteOffer routeOffer) {
        if (routeOffer.getRouteStepsJson() == null || routeOffer.getRouteStepsJson().isBlank()) {
            return List.of();
        }
        try {
            List<RouteStep> steps = json.readValue(routeOffer.getRouteStepsJson(), STEPS_TYPE);
            return steps == null ? List.of() : steps;
        } catch (Exception exception) {
            return List.of();
        }
    }

    private String writeRouteSteps(List<RouteStep> steps) {
        try {
            return json.writeValueAsString(steps == null ? List.of() : steps);
        } catch (Exception exception) {
            return "[]";
        }
    }

    private String writeRoutePath(List<RouteGeometryPointDTO> routePath) {
        try {
            return json.writeValueAsString(routePath);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Failed to persist Google route geometry", exception);
        }
    }

    private String writeLongList(List<Long> values) {
        try {
            return json.writeValueAsString(values == null ? List.of() : values);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Failed to persist route candidate metadata", exception);
        }
    }

    private String writeNoStopRanges(List<NoStopRange> ranges) {
        try {
            return json.writeValueAsString(ranges == null ? List.of() : ranges);
        } catch (Exception exception) {
            return "[]";
        }
    }
}
