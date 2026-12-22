package com.startup.social.driver;

import com.startup.social.dto.DriverPointRedemptionRequestDTO;
import com.startup.social.dto.DriverProfileResponseDTO;
import com.startup.social.entity.RideRequest;
import com.startup.social.entity.User;

/**
 * Atla Puan: sürücü yolcu getirince kazanır, anlaşmalı mekânda harcar. Nakde dönmez.
 * driver_point_transactions tablosunun sahibi; her değişiklik oraya bir satır yazar.
 */
public interface DriverPoints {

    /** Tamamlanan yolculuğun puanı; yolcu binmediyse ya da puan zaten verildiyse 0. */
    int award(RideRequest completedRide);

    DriverProfileResponseDTO redeem(User driver, DriverPointRedemptionRequestDTO request);
}
