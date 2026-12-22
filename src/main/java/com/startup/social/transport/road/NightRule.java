package com.startup.social.transport.road;

import com.startup.social.config.FeatureFlags;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalTime;
import java.util.List;

/**
 * Gece kimse ara sokakta beklemesin ve uzun yürümesin (özellik: night-rule). Uygulama yalnızca otobüs durağı ya da
 * ana cadde seçer; yolcu ara sokağı ancak uyarıyı onaylayarak kendisi seçebilir.
 */
@Component
public class NightRule {

    private static final double WALK_SHARE = 0.7;

    private final Clock clock;
    private final FeatureFlags features;
    private final LocalTime from;
    private final LocalTime until;

    public NightRule(Clock clock, FeatureFlags features,
                     @Value("${app.night.from:22:00}") String from,
                     @Value("${app.night.until:06:00}") String until) {
        this.clock = clock;
        this.features = features;
        this.from = LocalTime.parse(from);
        this.until = LocalTime.parse(until);
    }

    public boolean applies() {
        LocalTime now = LocalTime.now(clock);
        boolean night = from.isAfter(until)
                ? !now.isBefore(from) || now.isBefore(until)
                : !now.isBefore(from) && now.isBefore(until);
        return night && features.isEnabled("night-rule");
    }

    public int walk(int maxMeters) {
        return applies() ? (int) Math.round(maxMeters * WALK_SHARE) : maxMeters;
    }

    public List<NoStopRange> ranges(List<NoStopRange> ranges) {
        if (!applies()) {
            return ranges;
        }
        return ranges.stream()
                .map(range -> range.kind() == NoStopRange.Kind.SIDE_STREET
                        ? new NoStopRange(range.startMeters(), range.endMeters(), NoStopRange.Kind.NIGHT_SIDE_STREET)
                        : range)
                .toList();
    }
}
