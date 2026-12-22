package com.startup.social.transport.live;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RouteWatchTest {

    private static final Instant START = Instant.parse("2026-12-23T09:00:00Z");
    private final RouteWatch watch = new RouteWatch();

    @Test
    void leavingTheRouteForAMinuteIsToldOnce() {
        assertFalse(at(0, 20));
        assertFalse(at(10, 800));
        assertFalse(at(40, 900));
        assertFalse(at(69, 900));
        assertTrue(at(70, 900));
        assertFalse(at(80, 1_500), "aynı ayrılış ikinci kez söylenmez");
        assertTrue(watch.offRoute());
    }

    @Test
    void oneWrongGpsPointIsNoAlarm() {
        at(0, 20);
        assertFalse(at(10, 5_000));
        assertFalse(at(20, 30));
        assertFalse(at(200, 5_000));
        assertFalse(at(210, 30));
    }

    @Test
    void twoPointsWithALongPauseAreNotEnough() {
        at(0, 20);
        assertFalse(at(10, 900));
        assertFalse(at(300, 900), "tünelden çıkan telefon");
        assertTrue(at(310, 900));
    }

    @Test
    void theWayToTheStartDoesNotCount() {
        for (int second = 0; second < 600; second += 10) {
            assertFalse(at(second, 3_000));
        }
        assertFalse(watch.offRoute());
    }

    @Test
    void afterComingBackANewDepartureIsToldAgain() {
        at(0, 20);
        at(10, 900);
        at(50, 900);
        assertTrue(at(80, 900));
        at(90, 400);
        assertTrue(watch.offRoute(), "yola yaklaşmak dönmek değildir");
        at(100, 50);
        assertFalse(watch.offRoute());
        at(110, 900);
        at(150, 900);
        assertTrue(at(180, 900));
    }

    private boolean at(int second, int meters) {
        return watch.update(meters, START.plusSeconds(second));
    }
}
