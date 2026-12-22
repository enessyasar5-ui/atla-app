package com.startup.social.transport.trip;

import com.startup.social.dto.TripSessionResponseDTO;
import com.startup.social.entity.TripSession;
import com.startup.social.entity.User;

import java.util.List;
import java.util.Optional;

/** Seferler: sürücü yola çıktı, sefer bitti. trip_sessions tablosunun sahibi. */
public interface Trips {

    /** Seferi başlatır; aynı rota zaten başlamışsa o seferi döner. Sürücünün aynı anda tek seferi olabilir. */
    TripSessionResponseDTO start(User driver, Long routeOfferId);

    /** Seferi bitirir ve açık kalan talepleri kapatır. */
    TripSessionResponseDTO end(User driver, Long routeOfferId);

    Optional<TripSession> find(Long tripId);

    Optional<TripSession> active(Long routeOfferId);

    List<TripSession> allActive();
}
