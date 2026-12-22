package com.startup.social.transport.road;

import com.startup.social.service.GoogleApiBudget;
import tools.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Yolcunun bulunduğu yerden biniş noktasına GERÇEK yürüme mesafesi (Google Routes, travelMode=WALK).
 *
 * Neden: kuş uçuşu mesafe yanıltıcı. Otoyolun ya da derenin karşısındaki durak kuş uçuşu 120 m görünür,
 * yürüyerek 1.5 km olabilir. Sonuçlar ~1 m hassasiyetle önbelleğe alınır (aynı nokta tekrar sorulmaz).
 * Anahtar yoksa ya da Google yanıt vermezse boş döner → çağıran kuş uçuşu mesafeyle devam eder.
 */
@Service
public class WalkingDistanceService {

    private static final Logger LOGGER = LoggerFactory.getLogger(WalkingDistanceService.class);
    private static final int CACHE_LIMIT = 5_000;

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
    /** Gerçek yaya rotası: metre + çizgi (Google encoded polyline, haritada çizmek için). */
    public record WalkRoute(int meters, String encodedPolyline) {
    }

    private final Map<String, WalkRoute> cache = new LinkedHashMap<>(256, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, WalkRoute> eldest) {
            return size() > CACHE_LIMIT;
        }
    };

    public WalkingDistanceService(RestClient.Builder restClientBuilder,
                                  @Value("${app.google.routes.base-url:https://routes.googleapis.com}") String baseUrl,
                                  @Value("${app.google.routes.api-key:}") String apiKey) {
        this.restClient = restClientBuilder.baseUrl(baseUrl).build();
        this.apiKey = apiKey == null ? "" : apiKey.trim();
    }

    public OptionalInt walkingMeters(double fromLatitude, double fromLongitude, double toLatitude, double toLongitude) {
        return walkingRoute(fromLatitude, fromLongitude, toLatitude, toLongitude)
                .map(route -> OptionalInt.of(route.meters()))
                .orElse(OptionalInt.empty());
    }

    public Optional<WalkRoute> walkingRoute(double fromLatitude, double fromLongitude, double toLatitude, double toLongitude) {
        if (apiKey.isBlank()) {
            return Optional.empty();
        }
        String key = String.format(java.util.Locale.ROOT, "%.5f,%.5f>%.5f,%.5f", fromLatitude, fromLongitude, toLatitude, toLongitude);
        synchronized (cache) {
            WalkRoute cached = cache.get(key);
            if (cached != null) {
                return Optional.of(cached);
            }
        }
        if (!withinBudget(GoogleApiBudget.Api.WALKING)) {
            return Optional.empty();
        }
        try {
            JsonNode response = restClient.post()
                    .uri("/directions/v2:computeRoutes")
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("X-Goog-Api-Key", apiKey)
                    .header("X-Goog-FieldMask", "routes.distanceMeters,routes.polyline.encodedPolyline")
                    .body(Map.of(
                            "origin", waypoint(fromLatitude, fromLongitude),
                            "destination", waypoint(toLatitude, toLongitude),
                            "travelMode", "WALK"))
                    .retrieve()
                    .body(JsonNode.class);
            JsonNode route = response == null ? null : response.path("routes").path(0);
            if (route == null || !route.path("distanceMeters").isNumber()) {
                return Optional.empty();
            }
            String polyline = route.path("polyline").path("encodedPolyline").asString(null);
            WalkRoute walkRoute = new WalkRoute(route.path("distanceMeters").asInt(), polyline);
            synchronized (cache) {
                cache.put(key, walkRoute);
            }
            return Optional.of(walkRoute);
        } catch (RestClientException exception) {
            LOGGER.warn("Google walking distance request failed, using straight-line distance: {}", exception.getMessage());
            return Optional.empty();
        }
    }

    private static Map<String, Object> waypoint(double latitude, double longitude) {
        return Map.of("location", Map.of("latLng", Map.of("latitude", latitude, "longitude", longitude)));
    }
}
