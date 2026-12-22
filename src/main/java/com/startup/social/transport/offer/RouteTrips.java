package com.startup.social.transport.offer;

import com.startup.social.entity.TripSession;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;

/** Rota ilanının, seferi hakkında bilmesi gereken. Bunu sefer modülü sağlar. */
public interface RouteTrips {

    Optional<TripSession> active(Long routeOfferId);

    /** Rota numarasına göre başlamış seferler; seferi olmayan rota listede yoktur. */
    Map<Long, TripSession> active(Collection<Long> routeOfferIds);
}
