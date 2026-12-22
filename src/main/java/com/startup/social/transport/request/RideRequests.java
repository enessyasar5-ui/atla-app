package com.startup.social.transport.request;

import com.startup.social.dto.RideRequestCreateRequestDTO;
import com.startup.social.dto.RideRequestResponseDTO;
import com.startup.social.entity.RideRequestStatus;
import com.startup.social.entity.User;

import java.util.List;

/**
 * Yolculuk talebi: yolcu ister, sürücü onaylar, PIN ile binilir, yolculuk biter.
 * ride_requests tablosunun sahibi. Her değişiklik önce rotayı kilitler.
 */
public interface RideRequests {

    /** Sürücü, yol kenarında bekleyen yolcuyu alır: onaylı talep oluşur ve o yolcuyu başka sürücü alamaz. */
    RideRequestResponseDTO acceptWaiting(User driver, Long intentId);

    RideRequestResponseDTO create(User passenger, RideRequestCreateRequestDTO request);

    /** Onaylı sürücüye rotalarına gelen talepler, diğer herkese kendi talepleri. PIN'i yalnızca yolcu görür. */
    List<RideRequestResponseDTO> list(User user);

    RideRequestResponseDTO changeStatus(User user, Long rideRequestId, RideRequestStatus nextStatus);

    /** Sürücü yolcunun PIN'ini girer; 5 yanlış denemede kilitlenir. */
    RideRequestResponseDTO boardWithPin(User driver, Long rideRequestId, String pin);

    /** Yolcu "bindim" der (PIN özelliği kapalıyken). */
    RideRequestResponseDTO board(User passenger, Long rideRequestId);

    /** Sürücü durağa geldi ve beklemeye başladı. */
    RideRequestResponseDTO startWaiting(User driver, Long rideRequestId);

    /** Onaylı yolcu ve bineceği yer. */
    record Rider(Long rideId, Long userId, boolean onBoard, double pickupLatitude, double pickupLongitude) {
    }

    List<Rider> approvedRiders(Long routeOfferId);

    /** Yolcu gelmedi; sürücü en az 3 dakika beklemiş olmalı. */
    RideRequestResponseDTO markNoShow(User driver, Long rideRequestId);
}
