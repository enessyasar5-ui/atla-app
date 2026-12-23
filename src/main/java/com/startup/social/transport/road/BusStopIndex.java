package com.startup.social.transport.road;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * ESHOT otobüs durakları (≈12 bin), bellekte ızgara (grid) dizini.
 *
 * Neden: otobüs durağı, aracın caddede yasal ve güvenle yanaşabildiği nokta. Caddenin her yerinde
 * durulmaz (kavşak, sağa dönüş şeridi, hızlı yol); durak cebinde durulur. Biniş/iniş noktası
 * seçilirken önce rotadaki ESHOT durakları denenir (bkz. StopPointSelector).
 *
 * Veri: src/main/resources/data/eshot-duraklar.csv (scripts/update-eshot-stops.py ile yenilenir).
 */
@Component
public class BusStopIndex {

    private static final Logger LOGGER = LoggerFactory.getLogger(BusStopIndex.class);

    /** Izgara hücresi ≈ 550 m (enlem). Sorgu yarıçapı birkaç hücreyi kapsar. */
    private static final double CELL_DEGREES = 0.005;

    public record BusStop(long code, String name, double latitude, double longitude, String roadName, String district) {

        public BusStop(long code, String name, double latitude, double longitude, String roadName) {
            this(code, name, latitude, longitude, roadName, "");
        }
    }

    private final Map<Long, List<BusStop>> cells = new HashMap<>();
    private final int size;

    @org.springframework.beans.factory.annotation.Autowired
    public BusStopIndex(@Value("${app.transport.bus-stops.resource:data/eshot-duraklar.csv}") String resourcePath) {
        this(load(resourcePath));
    }

    BusStopIndex(List<BusStop> stops) {
        for (BusStop stop : stops) {
            cells.computeIfAbsent(cellKey(cellOf(stop.latitude()), cellOf(stop.longitude())), key -> new ArrayList<>()).add(stop);
        }
        this.size = stops.size();
        LOGGER.info("ESHOT bus stop index loaded: {} stops", size);
    }

    public int size() {
        return size;
    }

    /** Noktaya {@code radiusMeters} içindeki duraklar (sırasız). */
    public List<BusStop> within(double latitude, double longitude, double radiusMeters) {
        if (size == 0) {
            return List.of();
        }
        int span = (int) Math.ceil(radiusMeters / (CELL_DEGREES * 111_320.0 * Math.cos(Math.toRadians(latitude)))) + 1;
        long baseLat = cellOf(latitude);
        long baseLng = cellOf(longitude);
        List<BusStop> result = new ArrayList<>();
        for (long dLat = -span; dLat <= span; dLat++) {
            for (long dLng = -span; dLng <= span; dLng++) {
                for (BusStop stop : cells.getOrDefault(cellKey(baseLat + dLat, baseLng + dLng), List.of())) {
                    if (RoutePolylineMatcher.distanceMeters(latitude, longitude, stop.latitude(), stop.longitude()) <= radiusMeters) {
                        result.add(stop);
                    }
                }
            }
        }
        return result;
    }

    private static long cellOf(double degrees) {
        return (long) Math.floor(degrees / CELL_DEGREES);
    }

    private static long cellKey(long latCell, long lngCell) {
        return latCell * 1_000_003L + lngCell;
    }

    private static List<BusStop> load(String resourcePath) {
        ClassPathResource resource = new ClassPathResource(resourcePath);
        if (!resource.exists()) {
            LOGGER.warn("Bus stop data {} not found; pickups fall back to street rules only", resourcePath);
            return List.of();
        }
        List<BusStop> stops = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            boolean header = true;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank() || line.startsWith("#")) {
                    continue;
                }
                if (header) { // kod;ad;enlem;boylam;yol;ilce
                    header = false;
                    continue;
                }
                String[] parts = line.split(";", -1);
                if (parts.length < 5) {
                    continue;
                }
                try {
                    stops.add(new BusStop(
                            Long.parseLong(parts[0].trim()),
                            parts[1].trim(),
                            Double.parseDouble(parts[2].trim()),
                            Double.parseDouble(parts[3].trim()),
                            parts[4].trim(),
                            parts.length > 5 ? parts[5].trim() : ""));
                } catch (NumberFormatException ignored) {
                    // bozuk satır: atla
                }
            }
        } catch (IOException exception) {
            LOGGER.warn("Bus stop data could not be read; pickups fall back to street rules only", exception);
            return List.of();
        }
        return stops;
    }
}
