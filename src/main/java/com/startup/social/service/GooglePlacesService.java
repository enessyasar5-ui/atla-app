package com.startup.social.service;

import tools.jackson.databind.JsonNode;
import com.startup.social.dto.PlaceDTO;
import com.startup.social.dto.PlaceSuggestionDTO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Adres arama ve adres bulma işlerini Google'a sunucu tarafından yaptırır.
 *
 * Neden backend'de? Web sitesi bunu tarayıcıdaki Google JS kütüphanesiyle yapıyordu;
 * mobilde o kütüphane yok. Burada yapınca Android, iOS ve web aynı uç noktayı kullanır,
 * Google anahtarı da uygulamanın içine gömülmez.
 *
 * Kullanılan Google API'leri (Google Cloud Console'da açık olmalı):
 *  - Places API (New): öneriler + yer detayı
 *  - Geocoding API: koordinat -> adres
 */
@Service
public class GooglePlacesService {

    private static final Logger LOGGER = LoggerFactory.getLogger(GooglePlacesService.class);
    private static final String DETAILS_FIELD_MASK = "id,displayName,formattedAddress,location";
    private static final double LOCATION_BIAS_RADIUS_METERS = 30_000;

    private final RestClient placesClient;
    private final RestClient geocodingClient;
    private final String apiKey;

    private GoogleApiBudget budget;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setBudget(GoogleApiBudget budget) {
        this.budget = budget;
    }

    private boolean withinBudget(GoogleApiBudget.Api api) {
        return budget == null || budget.tryAcquire(api);
    }

    public GooglePlacesService(RestClient.Builder restClientBuilder,
                               @Value("${app.google.places.base-url:https://places.googleapis.com}") String placesBaseUrl,
                               @Value("${app.google.geocoding.base-url:https://maps.googleapis.com}") String geocodingBaseUrl,
                               @Value("${app.google.places.api-key:}") String apiKey) {
        this.placesClient = restClientBuilder.clone().baseUrl(placesBaseUrl).build();
        this.geocodingClient = restClientBuilder.clone().baseUrl(geocodingBaseUrl).build();
        this.apiKey = apiKey == null ? "" : apiKey.trim();
    }

    /**
     * Kullanıcı yazdıkça öneri listesi.
     *
     * @param sessionToken Aynı arama oturumundaki (yazmaya başla → bir öneri seç) tüm istekler için
     *                     aynı rastgele değer. Google bunu tek oturum sayıp daha ucuz faturalar.
     * @param latitude     Doluysa sonuçlar bu konumun çevresine öncelik verir.
     */
    public List<PlaceSuggestionDTO> autocomplete(String query, String sessionToken, Double latitude, Double longitude) {
        if (apiKey.isBlank()) {
            LOGGER.warn("Google Places API key is not configured, autocomplete disabled");
            return List.of();
        }
        if (!withinBudget(GoogleApiBudget.Api.PLACES)) {
            return List.of();
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("input", query);
        body.put("languageCode", "tr");
        body.put("regionCode", "tr");
        if (sessionToken != null && !sessionToken.isBlank()) {
            body.put("sessionToken", sessionToken);
        }
        if (latitude != null && longitude != null) {
            body.put("locationBias", Map.of("circle", Map.of(
                    "center", Map.of("latitude", latitude, "longitude", longitude),
                    "radius", LOCATION_BIAS_RADIUS_METERS
            )));
        }

        JsonNode response;
        try {
            response = placesClient.post()
                    .uri("/v1/places:autocomplete")
                    .header("X-Goog-Api-Key", apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RestClientException exception) {
            LOGGER.warn("Google Places autocomplete request failed", exception);
            return List.of();
        }

        List<PlaceSuggestionDTO> suggestions = new ArrayList<>();
        if (response == null) {
            return suggestions;
        }
        for (JsonNode suggestion : response.path("suggestions")) {
            JsonNode prediction = suggestion.path("placePrediction");
            String placeId = prediction.path("placeId").asString("");
            if (placeId.isBlank()) {
                continue; // "sorgu önerisi" tipindeki satırlar yer değil, atla
            }
            suggestions.add(new PlaceSuggestionDTO(
                    placeId,
                    prediction.path("structuredFormat").path("mainText").path("text")
                            .asString(prediction.path("text").path("text").asString("")),
                    prediction.path("structuredFormat").path("secondaryText").path("text").asString("")
            ));
        }
        return suggestions;
    }

    /** Seçilen önerinin koordinatı ve tam adresi. */
    public Optional<PlaceDTO> getPlace(String placeId, String sessionToken) {
        if (apiKey.isBlank() || !withinBudget(GoogleApiBudget.Api.PLACES)) {
            return Optional.empty();
        }

        JsonNode place;
        try {
            place = placesClient.get()
                    .uri(uriBuilder -> {
                        uriBuilder.path("/v1/places/{placeId}").queryParam("languageCode", "tr");
                        if (sessionToken != null && !sessionToken.isBlank()) {
                            uriBuilder.queryParam("sessionToken", sessionToken);
                        }
                        return uriBuilder.build(placeId);
                    })
                    .header("X-Goog-Api-Key", apiKey)
                    .header("X-Goog-FieldMask", DETAILS_FIELD_MASK)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RestClientException exception) {
            LOGGER.warn("Google Places details request failed for {}", placeId, exception);
            return Optional.empty();
        }

        if (place == null || !place.path("location").has("latitude")) {
            return Optional.empty();
        }
        return Optional.of(new PlaceDTO(
                place.path("id").asString(placeId),
                place.path("displayName").path("text").asString(""),
                place.path("formattedAddress").asString(""),
                place.path("location").path("latitude").asDouble(),
                place.path("location").path("longitude").asDouble()
        ));
    }

    /** Haritada dokunulan / sürüklenen noktanın okunabilir adresi. */
    public Optional<PlaceDTO> reverseGeocode(double latitude, double longitude) {
        if (apiKey.isBlank() || !withinBudget(GoogleApiBudget.Api.PLACES)) {
            return Optional.empty();
        }

        JsonNode response;
        try {
            response = geocodingClient.get()
                    .uri(uriBuilder -> uriBuilder.path("/maps/api/geocode/json")
                            .queryParam("latlng", latitude + "," + longitude)
                            .queryParam("language", "tr")
                            .queryParam("key", apiKey)
                            .build())
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RestClientException exception) {
            // Not: hata mesajını loglarken URL'yi yazdırmıyoruz, içinde anahtar var.
            LOGGER.warn("Google reverse geocoding request failed: {}", exception.getClass().getSimpleName());
            return Optional.empty();
        }

        if (response == null || !"OK".equals(response.path("status").asString())) {
            if (response != null) {
                LOGGER.warn("Google reverse geocoding returned status {}", response.path("status").asString());
            }
            return Optional.empty();
        }
        JsonNode first = response.path("results").path(0);
        return Optional.of(new PlaceDTO(
                first.path("place_id").asString(""),
                "",
                first.path("formatted_address").asString(""),
                latitude,
                longitude
        ));
    }
}
