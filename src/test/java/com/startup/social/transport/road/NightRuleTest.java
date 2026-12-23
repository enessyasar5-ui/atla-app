package com.startup.social.transport.road;

import com.startup.social.config.FeatureFlags;
import com.startup.social.dto.RouteGeometryPointDTO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NightRuleTest {

    private static final ZoneId ISTANBUL = ZoneId.of("Europe/Istanbul");
    private static final List<NoStopRange> SIDE_STREET = List.of(new NoStopRange(0, 5_000, NoStopRange.Kind.SIDE_STREET));
    private static final List<RouteGeometryPointDTO> PATH = List.of(point(38.4600, 27.2000), point(38.4700, 27.2000));

    @ParameterizedTest(name = "{0} gece mi: {1}")
    @CsvSource({"21:59,false", "22:00,true", "00:00,true", "05:59,true", "06:00,false", "12:00,false"})
    void nightIsFromTenToSix(String time, boolean night) {
        assertEquals(night, at(time).applies());
    }

    @ParameterizedTest(name = "{0}: {1}")
    @CsvSource({"00:59,false", "01:00,true", "04:59,true", "05:00,false", "23:00,false"})
    void aNightInsideOneDayWorksToo(String time, boolean night) {
        assertEquals(night, new NightRule(clockAt(time), new FeatureFlags(), "01:00", "05:00").applies());
    }

    @Test
    void theClockIsTheOneInIstanbul() {
        // 20:30 UTC = 23:30 İstanbul
        Clock clock = Clock.fixed(Instant.parse("2026-12-23T20:30:00Z"), ISTANBUL);
        assertTrue(new NightRule(clock, new FeatureFlags(), "22:00", "06:00").applies());
    }

    @Test
    void atNightTheAppDoesNotChooseASideStreet() {
        assertEquals(StopPointSelector.PointType.SIDE_STREET, select(at("12:00")).orElseThrow().type());
        assertTrue(select(at("23:00")).isEmpty());
    }

    @Test
    void thePassengerCanStillChooseItButMustConfirm() {
        assertEquals(OwnStop.Verdict.ALLOWED, OwnStop.check(PATH, at("12:00").ranges(SIDE_STREET), 38.4650, 27.2000).verdict());
        OwnStop night = OwnStop.check(PATH, at("23:00").ranges(SIDE_STREET), 38.4650, 27.2000);
        assertEquals(OwnStop.Verdict.DOUBTFUL, night.verdict());
        assertEquals(OwnStop.Reason.NIGHT_SIDE_STREET, night.reason());
    }

    @Test
    void theWalkGetsShorter() {
        assertEquals(900, at("12:00").walk(900));
        assertEquals(630, at("23:00").walk(900));
    }

    @Test
    void itCanBeTurnedOff() {
        FeatureFlags off = new FeatureFlags();
        off.setFeatures(Map.of("night-rule", false));
        assertEquals(900, new NightRule(clockAt("23:00"), off, "22:00", "06:00").walk(900));
    }

    private static java.util.Optional<StopPointSelector.StopPoint> select(NightRule rule) {
        return StopPointSelector.select(PATH, rule.ranges(SIDE_STREET), List.of(), 38.4650, 27.2005, 500);
    }

    private static NightRule at(String time) {
        return new NightRule(clockAt(time), new FeatureFlags(), "22:00", "06:00");
    }

    private static Clock clockAt(String time) {
        return Clock.fixed(java.time.LocalDateTime.parse("2026-12-23T" + time + ":00").atZone(ISTANBUL).toInstant(), ISTANBUL);
    }

    private static RouteGeometryPointDTO point(double latitude, double longitude) {
        RouteGeometryPointDTO point = new RouteGeometryPointDTO();
        point.setLatitude(latitude);
        point.setLongitude(longitude);
        return point;
    }
}
