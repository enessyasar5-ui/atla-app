package com.startup.social.feature.referral;

import com.startup.social.entity.RideRequest;
import com.startup.social.entity.User;

/** Davet et, kazan (özellik: referral). Kayıtta kodu bağlamak için account/SignUpStep'e takılır. */
public interface Referrals {

    record ReferralSummary(String code, String link, long invitedCount, long rewardedCount, int rewardPoints) {
    }

    /** Kişinin davet kodu (yoksa üretilir) ve kaç kişi getirdiği. */
    ReferralSummary summary(User user);

    /** Yolculuk tamamlanınca çağrılır: davetlinin ilk gerçek yolculuğuysa iki tarafa ödül. */
    void onRideCompleted(RideRequest rideRequest);
}
