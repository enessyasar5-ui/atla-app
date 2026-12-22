package com.startup.social.transport.road;

import com.startup.social.service.GoogleApiBudget;
import tools.jackson.databind.JsonNode;
import com.startup.social.dto.RouteGeometryPointDTO;
import com.startup.social.entity.VirtualStop;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class GoogleRoutesGeometryService implements RouteGeometryService {

    private static final Logger LOGGER = LoggerFactory.getLogger(GoogleRoutesGeometryService.class);
    private static final String PROVIDER = "GOOGLE_ROUTES";
    private static final String FALLBACK_PROVIDER = "LOCAL_ROUTE_FALLBACK";
    /** Sürücüye en fazla bu kadar rota gösterilir (Google Maps gibi: 1 öneri + 2 alternatif). */
    private static final int MAX_CANDIDATES = 3;
    // Adım verisi (talimat + adım çizgisi) otoyol/rampa parçalarını bulmak için: oralara durak konmaz.
    private static final String FIELD_MASK = "routes.distanceMeters,routes.duration,routes.polyline.encodedPolyline,"
            + "routes.legs.steps.polyline.encodedPolyline,routes.legs.steps.navigationInstruction";
    // Otoyol parçasının iki ucuna eklenen pay: kavşak/köprü altı gibi tam sınırdaki noktalara da durak konmasın.

    private final RestClient restClient;
    private final String apiKey;

    private GoogleApiBudget budget;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setBudget(GoogleApiBudget budget) {
        this.budget = budget;
    }

    private boolean withinBudget(GoogleApiBudget.Api api) {
        return budget == null || budget.tryAcquire(api);
    }

    private final RoadRules roadRules;

    public GoogleRoutesGeometryService(RestClient.Builder restClientBuilder,
                                       RoadRules roadRules,
                                       @Value("${app.google.routes.base-url:https://routes.googleapis.com}") String baseUrl,
                                       @Value("${app.google.routes.api-key:}") String apiKey) {
        this.restClient = restClientBuilder.baseUrl(baseUrl).build();
        this.roadRules = roadRules;
        this.apiKey = apiKey == null ? "" : apiKey.trim();
    }

    @Override
    public RouteGeometryResult computeRoute(VirtualStop originStop,
                                            VirtualStop destinationStop,
                                            List<VirtualStop> waypoints) {
        List<RouteGeometryResult> routes = computeGoogleRoutes(originStop, destinationStop, waypoints, false, false, PROVIDER);
        return routes.isEmpty() ? fallbackRoute(originStop, destinationStop, waypoints) : routes.getFirst();
    }

    @Override
    public List<RouteGeometryResult> computeRouteCandidates(VirtualStop originStop,
                                                            VirtualStop destinationStop,
                                                            List<VirtualStop> waypoints) {
        if (apiKey.isBlank()) {
            LOGGER.warn("Google Routes API key is not configured, using local route fallback");
            return List.of(fallbackRoute(originStop, destinationStop, waypoints));
        }

        List<RouteGeometryResult> candidates = new ArrayList<>();
        candidates.addAll(computeGoogleRoutes(originStop, destinationStop, waypoints, true, false, PROVIDER));
        candidates.addAll(computeGoogleRoutes(
                originStop,
                destinationStop,
                waypoints,
                true,
                true,
                "GOOGLE_ROUTES_AVOID_HIGHWAYS"
        ));

        List<RouteGeometryResult> uniqueCandidates = dedupeRoutes(candidates);
        return uniqueCandidates.isEmpty()
                ? List.of(fallbackRoute(originStop, destinationStop, waypoints))
                : uniqueCandidates;
    }

    private List<RouteGeometryResult> computeGoogleRoutes(VirtualStop originStop,
                                                          VirtualStop destinationStop,
                                                          List<VirtualStop> waypoints,
                                                          boolean computeAlternativeRoutes,
                                                          boolean avoidHighways,
                                                          String provider) {
        if (apiKey.isBlank() || !withinBudget(GoogleApiBudget.Api.ROUTES)) {
            return List.of();
        }

        JsonNode response;
        try {
            response = restClient.post()
                    .uri("/directions/v2:computeRoutes")
                    .header("X-Goog-Api-Key", apiKey)
                    .header("X-Goog-FieldMask", FIELD_MASK)
                    .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                    .body(buildRequestBody(originStop, destinationStop, waypoints, computeAlternativeRoutes, avoidHighways))
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RestClientException exception) {
            LOGGER.warn("Google Routes API request failed, using local route fallback", exception);
            return List.of();
        }

        JsonNode routes = response != null && response.hasNonNull("routes") && response.get("routes").isArray()
                ? response.get("routes")
                : null;
        if (routes == null || routes.isEmpty()) {
            LOGGER.warn("Google Routes API returned no route, using local route fallback");
            return List.of();
        }

        List<RouteGeometryResult> routeResults = new ArrayList<>();
        for (JsonNode route : routes) {
            String encodedPolyline = route.path("polyline").path("encodedPolyline").asString(null);
            if (encodedPolyline == null || encodedPolyline.isBlank()) {
                continue;
            }
            List<RouteGeometryPointDTO> routePath = decodePolyline(encodedPolyline);
            double routeLength = pathLengthMeters(routePath);
            List<RouteStep> steps = routeSteps(route, routeLength);
            routeResults.add(new RouteGeometryResult(
                    encodedPolyline,
                    routePath,
                    route.path("distanceMeters").isNumber() ? route.path("distanceMeters").asInt() : null,
                    parseDurationSeconds(route.path("duration").asString(null)),
                    provider,
                    roadRules.ranges(steps, routeLength),
                    steps
            ));
        }

        if (routeResults.isEmpty()) {
            LOGGER.warn("Google Routes API returned routes without polylines, using local route fallback");
        }
        return routeResults;
    }

    private RouteGeometryResult fallbackRoute(VirtualStop originStop,
                                              VirtualStop destinationStop,
                                              List<VirtualStop> waypoints) {
        List<RouteGeometryPointDTO> routePath = new ArrayList<>();
        routePath.add(new RouteGeometryPointDTO(originStop.getLatitude(), originStop.getLongitude()));
        if (waypoints != null) {
            waypoints.forEach(waypoint -> routePath.add(
                    new RouteGeometryPointDTO(waypoint.getLatitude(), waypoint.getLongitude())
            ));
        }
        routePath.add(new RouteGeometryPointDTO(destinationStop.getLatitude(), destinationStop.getLongitude()));

        int distanceMeters = 0;
        for (int index = 0; index < routePath.size() - 1; index += 1) {
            distanceMeters += Math.round(distanceMeters(routePath.get(index), routePath.get(index + 1)));
        }

        int durationSeconds = Math.max(60, Math.round(distanceMeters / 13.9f));
        return new RouteGeometryResult(null, routePath, distanceMeters, durationSeconds, FALLBACK_PROVIDER);
    }

    private double distanceMeters(RouteGeometryPointDTO left, RouteGeometryPointDTO right) {
        double earthRadiusMeters = 6_371_000;
        double leftLatitude = Math.toRadians(left.getLatitude());
        double rightLatitude = Math.toRadians(right.getLatitude());
        double deltaLatitude = Math.toRadians(right.getLatitude() - left.getLatitude());
        double deltaLongitude = Math.toRadians(right.getLongitude() - left.getLongitude());

        double haversine = Math.sin(deltaLatitude / 2) * Math.sin(deltaLatitude / 2)
                + Math.cos(leftLatitude) * Math.cos(rightLatitude)
                * Math.sin(deltaLongitude / 2) * Math.sin(deltaLongitude / 2);
        return earthRadiusMeters * 2 * Math.atan2(Math.sqrt(haversine), Math.sqrt(1 - haversine));
    }

    private Map<String, Object> buildRequestBody(VirtualStop originStop,
                                                 VirtualStop destinationStop,
                                                 List<VirtualStop> waypoints,
                                                 boolean computeAlternativeRoutes,
                                                 boolean avoidHighways) {
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("origin", waypoint(originStop));
        request.put("destination", waypoint(destinationStop));
        if (waypoints != null && !waypoints.isEmpty()) {
            request.put("intermediates", waypoints.stream().map(this::waypoint).toList());
        }
        request.put("travelMode", "DRIVE");
        request.put("routingPreference", "TRAFFIC_AWARE");
        request.put("computeAlternativeRoutes", computeAlternativeRoutes);
        if (avoidHighways) {
            request.put("routeModifiers", Map.of("avoidHighways", true));
        }
        request.put("languageCode", "tr");
        request.put("polylineQuality", "HIGH_QUALITY");
        request.put("polylineEncoding", "ENCODED_POLYLINE");
        return request;
    }

    /**
     * Aynı yolu tekrar eden adayları ayıklar ve en fazla MAX_CANDIDATES rota bırakır.
     * Sıra korunur: ilk istekteki ilk rota Google'ın önerdiği rotadır, listede hep başta kalır.
     */
    private List<RouteGeometryResult> dedupeRoutes(List<RouteGeometryResult> routes) {
        List<RouteGeometryResult> uniqueRoutes = new ArrayList<>();
        for (RouteGeometryResult route : routes) {
            boolean duplicate = uniqueRoutes.stream().anyMatch(kept -> isSameRoute(kept, route));
            if (!duplicate) {
                uniqueRoutes.add(route);
            }
            if (uniqueRoutes.size() == MAX_CANDIDATES) {
                break;
            }
        }
        return uniqueRoutes;
    }

    private boolean isSameRoute(RouteGeometryResult first, RouteGeometryResult second) {
        String firstPolyline = first.encodedPolyline();
        if (firstPolyline != null && !firstPolyline.isBlank() && firstPolyline.equals(second.encodedPolyline())) {
            return true;
        }
        return RouteSimilarity.isSameRoute(first.routePath(), second.routePath());
    }

    private Map<String, Object> waypoint(VirtualStop stop) {
        return Map.of(
                "location",
                Map.of(
                        "latLng",
                        Map.of(
                                "latitude", stop.getLatitude(),
                                "longitude", stop.getLongitude()
                        )
                )
        );
    }

    private Integer parseDurationSeconds(String rawDuration) {
        if (rawDuration == null || rawDuration.isBlank() || !rawDuration.endsWith("s")) {
            return null;
        }

        try {
            return (int) Math.round(Double.parseDouble(rawDuration.substring(0, rawDuration.length() - 1)));
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    /**
     * Rotanın adımlarını, rotanın başından itibaren metre olarak çıkarır (durak kuralları için).
     *
     * Her adımın kendi çizgisi var; adımları sırayla uç uca ekleyip her adımın nerede başlayıp
     * bittiğini ölçüyoruz. Adım çizgileri toplamı, ana rota çizgisinden birkaç metre farklı
     * olabildiği için adımlar ana rota uzunluğuna oranlanır.
     */
    private List<RouteStep> routeSteps(JsonNode route, double routeLengthMeters) {
        List<double[]> spans = new ArrayList<>();
        List<String[]> texts = new ArrayList<>();
        double stepsLength = 0;
        for (JsonNode leg : route.path("legs")) {
            for (JsonNode step : leg.path("steps")) {
                String stepPolyline = step.path("polyline").path("encodedPolyline").asString("");
                double stepLength = stepPolyline.isBlank() ? 0 : pathLengthMeters(decodePolyline(stepPolyline));
                JsonNode instruction = step.path("navigationInstruction");
                spans.add(new double[]{stepsLength, stepsLength + stepLength});
                texts.add(new String[]{instruction.path("maneuver").asString(null), instruction.path("instructions").asString(null)});
                stepsLength += stepLength;
            }
        }
        if (spans.isEmpty() || stepsLength <= 0 || routeLengthMeters <= 0) {
            return List.of();
        }
        double scale = routeLengthMeters / stepsLength;
        List<RouteStep> steps = new ArrayList<>();
        for (int index = 0; index < spans.size(); index++) {
            steps.add(new RouteStep(spans.get(index)[0] * scale, spans.get(index)[1] * scale, texts.get(index)[0], texts.get(index)[1]));
        }
        return steps;
    }

    private double pathLengthMeters(List<RouteGeometryPointDTO> path) {
        double length = 0;
        for (int index = 0; index < path.size() - 1; index++) {
            RouteGeometryPointDTO a = path.get(index);
            RouteGeometryPointDTO b = path.get(index + 1);
            length += RoutePolylineMatcher.distanceMeters(a.getLatitude(), a.getLongitude(), b.getLatitude(), b.getLongitude());
        }
        return length;
    }

    private List<RouteGeometryPointDTO> decodePolyline(String encodedPolyline) {
        List<RouteGeometryPointDTO> points = new ArrayList<>();
        int index = 0;
        int latitude = 0;
        int longitude = 0;

        while (index < encodedPolyline.length()) {
            int[] latitudeResult = decodeNextValue(encodedPolyline, index);
            latitude += latitudeResult[0];
            index = latitudeResult[1];

            int[] longitudeResult = decodeNextValue(encodedPolyline, index);
            longitude += longitudeResult[0];
            index = longitudeResult[1];

            points.add(new RouteGeometryPointDTO(latitude / 1E5, longitude / 1E5));
        }

        return points;
    }

    private int[] decodeNextValue(String encodedPolyline, int startIndex) {
        int result = 0;
        int shift = 0;
        int index = startIndex;
        int nextByte;

        do {
            nextByte = encodedPolyline.charAt(index++) - 63;
            result |= (nextByte & 0x1f) << shift;
            shift += 5;
        } while (nextByte >= 0x20 && index < encodedPolyline.length());

        int delta = (result & 1) != 0 ? ~(result >> 1) : result >> 1;
        return new int[]{delta, index};
    }
}
