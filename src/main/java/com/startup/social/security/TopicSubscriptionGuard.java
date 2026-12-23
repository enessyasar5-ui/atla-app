package com.startup.social.security;

import com.startup.social.driver.Drivers;
import com.startup.social.entity.RideRequestStatus;
import com.startup.social.entity.TripSession;
import com.startup.social.entity.TripSessionStatus;
import com.startup.social.repository.RideRequestRepository;
import com.startup.social.repository.TripSessionRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * STOMP SUBSCRIBE yetkisi. Kimlik her zaman baglantidaki JWT'den gelir; istemcinin
 * kanal adinda yazdigi ID yalnizca "hangi kanal" bilgisidir, yetki kaniti degildir.
 * Taninmayan her kanal reddedilir (varsayilan: kapali).
 */
@Component
public class TopicSubscriptionGuard {

    private static final Pattern TRIP_LOCATION = Pattern.compile("^/topic/trip/(\\d+)/location$");
    private static final Pattern DRIVER_INTENTS = Pattern.compile("^/topic/driver/(\\d+)/passenger-intents$");
    /** Istemcinin SEND ile yazabilecegi TEK adres. Yetki (sürücü mü?) controller'da kontrol edilir. */
    private static final Pattern SEND_TRIP_LOCATION = Pattern.compile("^/app/trip/\\d+/location$");
    /** Bekleyen talep yetmez: sürücü evinden çıkarken konumu, henüz kabul etmediği birine gitmesin. */
    private static final EnumSet<RideRequestStatus> ACCEPTED = EnumSet.of(RideRequestStatus.APPROVED);

    private final TripSessionRepository tripSessionRepository;
    private final RideRequestRepository rideRequestRepository;
    private final Drivers drivers;

    public TopicSubscriptionGuard(TripSessionRepository tripSessionRepository,
                                  RideRequestRepository rideRequestRepository,
                                  Drivers drivers) {
        this.tripSessionRepository = tripSessionRepository;
        this.rideRequestRepository = rideRequestRepository;
        this.drivers = drivers;
    }

    @Transactional(readOnly = true)
    public boolean canSubscribe(String email, String destination) {
        if (email == null || destination == null) {
            return false;
        }

        Matcher trip = TRIP_LOCATION.matcher(destination);
        if (trip.matches()) {
            return canWatchTrip(email, Long.parseLong(trip.group(1)));
        }

        Matcher intents = DRIVER_INTENTS.matcher(destination);
        if (intents.matches()) {
            // Yalnizca kanalin sahibi olan sürücü kendi yolcu bildirimlerini dinleyebilir
            return drivers.belongsTo(Long.parseLong(intents.group(1)), email);
        }

        return false;
    }

    /**
     * STOMP SEND izin listesi (varsayilan: kapali). Istemci /topic veya /queue kanallarina
     * dogrudan yazamaz; yalnizca sunucunun kontrol ettigi /app uclarina mesaj gonderebilir.
     * Yeni bir @MessageMapping eklendiginde buraya da eklenmelidir.
     */
    public boolean canSend(String email, String destination) {
        if (email == null || destination == null) {
            return false;
        }
        return SEND_TRIP_LOCATION.matcher(destination).matches();
    }

    /** Canli konum: yolculugun sürücüsü ve o rotada onayli talebi olan yolcular. */
    private boolean canWatchTrip(String email, Long tripId) {
        TripSession session = tripSessionRepository.findById(tripId).orElse(null);
        if (session == null
                || session.getStatus() != TripSessionStatus.STARTED
                || session.getRouteOffer() == null
                || session.getRouteOffer().getDriver() == null) {
            return false;
        }
        if (email.equalsIgnoreCase(session.getRouteOffer().getDriver().getEmail())) {
            return true;
        }
        return rideRequestRepository.existsByRouteOffer_IdAndPassenger_EmailIgnoreCaseAndStatusIn(
                session.getRouteOffer().getId(), email, ACCEPTED);
    }
}
