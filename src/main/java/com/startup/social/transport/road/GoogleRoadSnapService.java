package com.startup.social.transport.road;

import com.startup.social.service.GoogleApiBudget;
import tools.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Service
public class GoogleRoadSnapService implements RoadSnapService {

    private static final Logger LOGGER = LoggerFactory.getLogger(GoogleRoadSnapService.class);
    private static final String GOOGLE_ROADS = "GOOGLE_ROADS";
    private static final String RAW_COORDINATE = "RAW_COORDINATE";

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

    public GoogleRoadSnapService(RestClient.Builder restClientBuilder,
                                 @Value("${app.google.roads.base-url:https://roads.googleapis.com}") String baseUrl,
                                 @Value("${app.google.roads.api-key:}") String apiKey) {
        this.restClient = restClientBuilder.baseUrl(baseUrl).build();
        this.apiKey = apiKey == null ? "" : apiKey.trim();
    }

    @Override
    public RoadSnapResult snapToNearestRoad(double latitude, double longitude) {
        if (apiKey.isBlank() || !withinBudget(GoogleApiBudget.Api.ROADS)) {
            return raw(latitude, longitude);
        }

        try {
            JsonNode response = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/v1/nearestRoads")
                            .queryParam("points", latitude + "," + longitude)
                            .queryParam("key", apiKey)
                            .build())
                    .retrieve()
                    .body(JsonNode.class);

            JsonNode snappedPoint = response != null
                    && response.hasNonNull("snappedPoints")
                    && response.get("snappedPoints").isArray()
                    && !response.get("snappedPoints").isEmpty()
                    ? response.get("snappedPoints").get(0)
                    : null;
            JsonNode location = snappedPoint == null ? null : snappedPoint.path("location");
            if (location == null
                    || !location.path("latitude").isNumber()
                    || !location.path("longitude").isNumber()) {
                return raw(latitude, longitude);
            }

            return new RoadSnapResult(
                    location.path("latitude").asDouble(),
                    location.path("longitude").asDouble(),
                    GOOGLE_ROADS,
                    true
            );
        } catch (RestClientException exception) {
            LOGGER.warn("Google Roads API request failed, using raw coordinate for route matching", exception);
            return raw(latitude, longitude);
        }
    }

    private RoadSnapResult raw(double latitude, double longitude) {
        return new RoadSnapResult(latitude, longitude, RAW_COORDINATE, false);
    }
}
