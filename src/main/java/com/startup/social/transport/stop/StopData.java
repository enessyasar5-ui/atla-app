package com.startup.social.transport.stop;

import com.startup.social.account.PersonalData;
import com.startup.social.entity.VirtualStop;
import com.startup.social.repository.StopSuggestionRepository;
import com.startup.social.repository.VirtualStopRepository;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** Haritadan seçilen nokta çoğu zaman kişinin evidir. Yolculuk kaydı durağa bağlı olduğu için satır kalır, yeri kabalaştırılır. */
@Component
class StopData implements PersonalData {

    private final VirtualStopRepository stops;
    private final StopSuggestionRepository suggestions;

    StopData(VirtualStopRepository stops, StopSuggestionRepository suggestions) {
        this.stops = stops;
        this.suggestions = suggestions;
    }

    @Override
    public String name() {
        return "stops";
    }

    @Override
    public Object export(Long userId) {
        return Stream.concat(
                stops.findAllByCreatedBy_Id(userId).stream().map(stop -> point(stop.getName(), stop.getLatitude(), stop.getLongitude())),
                suggestions.findAllByUser_Id(userId).stream().map(stop -> point(stop.getName(), stop.getLatitude(), stop.getLongitude()))
        ).distinct().toList();
    }

    private static Map<String, Object> point(String name, double latitude, double longitude) {
        return Map.of("name", name, "latitude", latitude, "longitude", longitude);
    }

    @Override
    public void forget(Long userId) {
        suggestions.deleteAllByUser_IdIn(List.of(userId));
        for (VirtualStop stop : stops.findAllByCreatedBy_Id(userId)) {
            stop.setCreatedBy(null);
            if (stop.isTemporaryStop()) {
                stop.setName("Silinmiş nokta");
                stop.setLatitude(roughly(stop.getLatitude()));
                stop.setLongitude(roughly(stop.getLongitude()));
                stop.setActive(false);
            }
        }
    }

    /** Yaklaşık 1 km: semt belli olur, kapı belli olmaz. */
    private static double roughly(double degrees) {
        return Math.round(degrees * 100) / 100.0;
    }
}
