package com.startup.social.transport.request;

import com.startup.social.entity.RideRequest;

import java.util.List;

/** Yolculuğun sonrasıyla ilgilenen modüller (puanlama, güvenlik) yolculuğu buradan okur; değiştiremez. */
public interface RideLookup {

    RideRequest find(Long rideRequestId);

    /** Kişinin yolcu ya da sürücü olduğu yolculuklar, yeniden eskiye. */
    List<RideRequest> of(Long userId);
}
