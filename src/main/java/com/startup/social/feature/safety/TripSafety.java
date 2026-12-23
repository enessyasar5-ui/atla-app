package com.startup.social.feature.safety;

import com.startup.social.entity.User;

import java.time.LocalDateTime;

/** Yolculuğu paylaşmak ve acil durum (özellik: trip-safety). trip_share_links tablosunun sahibi. */
public interface TripSafety {

    record ShareLinkView(String token, String url, LocalDateTime expiresAt) {
    }

    record PublicTripView(String driverFirstName, String vehicle, String plate, String color,
                                 String status, Double latitude, Double longitude, LocalDateTime locationAt,
                                 Double pickupLatitude, Double pickupLongitude, String pickupName,
                                 Double dropoffLatitude, Double dropoffLongitude, String dropoffName,
                                 boolean emergency, LocalDateTime expiresAt) {
    }

    record EmergencyContact(String name, String phone) {
    }

    record EmergencyResult(String shareUrl, boolean smsSent, String contactName) {
    }

    /** Yalnızca onaylanmış yolculuk paylaşılır: link sürücünün canlı konumunu gösterir. */
    ShareLinkView createShareLink(User user, Long rideRequestId);

    /** Girişsiz izleme sayfası; link süreli ve tahmin edilemez. */
    PublicTripView publicView(String token);

    /** Yolculuk ne durumda olursa olsun çalışır; link yalnızca onaylı yolculukta eklenir. */
    EmergencyResult emergency(User user, Long rideRequestId, Double latitude, Double longitude);

    EmergencyContact emergencyContact(User user);

    EmergencyContact updateEmergencyContact(User user, EmergencyContact contact);

    /** @return silinen eski link sayısı */
    long deleteLinksBefore(LocalDateTime time);
}
