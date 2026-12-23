package com.startup.social.transport.request;

import com.startup.social.account.Accounts;
import com.startup.social.config.FeatureFlags;
import com.startup.social.dto.RideRequestResponseDTO;
import com.startup.social.entity.RideRequest;
import com.startup.social.entity.RideRequestStatus;
import com.startup.social.entity.User;
import com.startup.social.exception.BadRequestException;
import com.startup.social.exception.ConflictException;
import com.startup.social.exception.ForbiddenException;
import com.startup.social.transport.offer.RouteOffers;
import com.startup.social.transport.trip.Trips;

import org.springframework.stereotype.Component;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;

/** Durakta olanlar: PIN, biniş, bekleme, gelmeyen yolcu. İşlemi (transaction) çağıran açar. */
@Component
class Boarding {

    private static final int MAX_BOARDING_PIN_ATTEMPTS = 5;
    /** "Gelmedi": sürücü durakta en az bu kadar bekledikten sonra işaretleyebilir. */
    private static final long NO_SHOW_MIN_WAIT_SECONDS = 180;
    private static final SecureRandom PIN_RANDOM = new SecureRandom();

    private final Rides rides;
    private final RideViews views;
    private final RouteOffers routes;
    private final Trips trips;
    private final Accounts accounts;
    private final FeatureFlags features;

    Boarding(Rides rides, RideViews views, RouteOffers routes,
             Trips trips, Accounts accounts, FeatureFlags features) {
        this.rides = rides;
        this.views = views;
        this.routes = routes;
        this.trips = trips;
        this.accounts = accounts;
        this.features = features;
    }

    /**
     * Sürücü, yolcunun ekranındaki 4 haneli PIN'i girer → biniş onaylanır. Yanlış araca binmeyi ve
     * "binmeden puan" istismarını önler. 5 yanlış denemede kilitlenir (yolcu yeniden talep etmeli).
     */
    RideRequestResponseDTO withPin(User driver, Long rideRequestId, String pin) {
        RideRequest rideRequest = rides.lock(rideRequestId);
        if (!rideRequest.getRouteOffer().getDriver().getId().equals(driver.getId())) {
            throw new ForbiddenException("Only the route driver can enter the boarding PIN");
        }
        Rides.ensureStatus(rideRequest, RideRequestStatus.APPROVED, "Only approved ride requests can be boarded");
        trips.active(rideRequest.getRouteOffer().getId())
                .orElseThrow(() -> new ConflictException("NO_ACTIVE_TRIP", "Boarding can only be confirmed during an active trip"));
        if (rideRequest.getPassengerBoardedAt() != null) {
            return views.of(rideRequest, driver);
        }
        int attempts = rideRequest.getBoardingPinAttempts() == null ? 0 : rideRequest.getBoardingPinAttempts();
        if (attempts >= MAX_BOARDING_PIN_ATTEMPTS) {
            throw new ConflictException("PIN_LOCKED", "Çok fazla yanlış deneme. Yolcu talebi iptal edip yeniden göndermeli.");
        }
        if (rideRequest.getBoardingPin() == null || pin == null
                || !MessageDigest.isEqual(rideRequest.getBoardingPin().getBytes(), pin.trim().getBytes())) {
            rideRequest.setBoardingPinAttempts(attempts + 1);
            rides.save(rideRequest);
            throw new BadRequestException("WRONG_PIN", "PIN yanlış (" + (MAX_BOARDING_PIN_ATTEMPTS - attempts - 1) + " deneme kaldı)");
        }
        rideRequest.setPassengerBoardedAt(LocalDateTime.now());
        return views.of(rides.save(rideRequest), driver);
    }

    /**
     * Yolcu "bindim" onayi. Yalnizca talebin yolcusu, onayli talepte ve yolculuk aktifken verebilir.
     * Puan bu onaya baglidir; boylece sürücü tek basina "tamamlandi" diyerek puan toplayamaz.
     */
    RideRequestResponseDTO bySelf(User user, Long rideRequestId) {
        RideRequest rideRequest = rides.lock(rideRequestId);

        if (!rideRequest.getPassenger().getId().equals(user.getId())) {
            throw new ForbiddenException("Only the passenger can confirm boarding");
        }
        if (features.isEnabled("boarding-pin")) {
            throw new ConflictException("PIN_REQUIRED", "Binişi sürücü, ekranındaki PIN'i girerek onaylar");
        }
        Rides.ensureStatus(rideRequest, RideRequestStatus.APPROVED, "Only approved ride requests can be boarded");
        trips.active(rideRequest.getRouteOffer().getId())
                .orElseThrow(() -> new ConflictException("NO_ACTIVE_TRIP", "Boarding can only be confirmed during an active trip"));

        if (rideRequest.getPassengerBoardedAt() == null) {
            rideRequest.setPassengerBoardedAt(LocalDateTime.now());
            rideRequest = rides.save(rideRequest);
        }
        return views.of(rideRequest, user);
    }

    RideRequestResponseDTO startWaiting(User driver, Long rideRequestId) {
        RideRequest rideRequest = rides.lock(rideRequestId);
        if (!rideRequest.getRouteOffer().getDriver().getId().equals(driver.getId())) {
            throw new ForbiddenException("Only the route driver can start waiting");
        }
        Rides.ensureStatus(rideRequest, RideRequestStatus.APPROVED, "Only approved ride requests can be waited for");
        if (rideRequest.getDriverWaitStartedAt() == null) {
            rideRequest.setDriverWaitStartedAt(LocalDateTime.now());
            rideRequest = rides.save(rideRequest);
            rides.push(rideRequest.getPassenger().getId(), "Sürücün durakta",
                    "Sürücün biniş noktasında seni bekliyor (3 dk).", "approach-" + rideRequest.getId());
        }
        return views.of(rideRequest, driver);
    }

    RideRequestResponseDTO markNoShow(User driver, Long rideRequestId) {
        RideRequest rideRequest = rides.lock(rideRequestId);
        if (!rideRequest.getRouteOffer().getDriver().getId().equals(driver.getId())) {
            throw new ForbiddenException("Only the route driver can mark a no-show");
        }
        Rides.ensureStatus(rideRequest, RideRequestStatus.APPROVED, "Only approved ride requests can be marked as no-show");
        if (rideRequest.getPassengerBoardedAt() != null) {
            throw new ConflictException("ALREADY_BOARDED", "Yolcu zaten bindi");
        }
        if (rideRequest.getDriverWaitStartedAt() == null
                || rideRequest.getDriverWaitStartedAt().isAfter(LocalDateTime.now().minusSeconds(NO_SHOW_MIN_WAIT_SECONDS))) {
            throw new ConflictException("WAIT_NOT_OVER", "Yolcuyu en az 3 dakika beklemelisin");
        }
        rideRequest.setStatus(RideRequestStatus.CANCELLED);
        rideRequest.setNoShow(true);
        User passenger = rideRequest.getPassenger();
        accounts.addNoShow(passenger.getId());
        RideRequest saved = rides.save(rideRequest);
        routes.redraw(saved.getRouteOffer());
        rides.push(passenger.getId(), "Sürücü seni bulamadı",
                "Sürücü durakta 3 dakika bekledi ve yoluna devam etti. Tekrarlayan gelmemeler hesabını kısıtlayabilir.",
                "noshow-" + saved.getId());
        return views.of(saved, driver);
    }

    static String newBoardingPin() {
        return String.format("%04d", PIN_RANDOM.nextInt(10_000));
    }
}
