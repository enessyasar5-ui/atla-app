package com.startup.social.transport.live;

import java.time.Duration;
import java.time.Instant;

/**
 * Sürücü planlanan yoldan ayrıldı mı? Yanlış alarm vermemek için sürücü önce yolda görülmüş olmalı, sonra en az bir
 * dakika ve üç ölçüm boyunca uzakta kalmalı: tek bir hatalı GPS noktası ya da yola çıkmadan önceki yer sayılmaz.
 */
class RouteWatch {

    static final int OFF_ROUTE_METERS = 500;
    private static final int ON_ROUTE_METERS = 200;
    private static final Duration PATIENCE = Duration.ofSeconds(60);
    private static final int MIN_SAMPLES = 3;

    private boolean seenOnRoute;
    private boolean offRoute;
    private Instant awaySince;
    private int awaySamples;

    /** @return true: sürücü şimdi yoldan ayrıldı (her ayrılışta bir kez) */
    boolean update(int metersFromRoute, Instant now) {
        if (metersFromRoute <= ON_ROUTE_METERS) {
            seenOnRoute = true;
            offRoute = false;
        }
        if (metersFromRoute <= OFF_ROUTE_METERS) {
            awaySince = null;
            awaySamples = 0;
            return false;
        }
        if (!seenOnRoute || offRoute) {
            return false;
        }
        if (awaySince == null) {
            awaySince = now;
        }
        awaySamples++;
        offRoute = awaySamples >= MIN_SAMPLES && Duration.between(awaySince, now).compareTo(PATIENCE) >= 0;
        return offRoute;
    }

    boolean offRoute() {
        return offRoute;
    }
}
