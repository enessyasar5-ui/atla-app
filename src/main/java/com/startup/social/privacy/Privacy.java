package com.startup.social.privacy;

import com.startup.social.entity.User;

import java.util.Map;

/**
 * KVKK: rıza, verimi indir, hesabımı sil. Hangi modülün hangi veriyi tuttuğunu bilmez;
 * her modül kendi verisini {@link com.startup.social.account.PersonalData} ile anlatır ve siler.
 */
public interface Privacy {

    Map<String, Object> status(User user);

    /** Güncel koşulları kabul eder. */
    Map<String, Object> acceptTerms(User user, boolean locationConsent);

    Map<String, Object> updateLocationConsent(User user, boolean consent);

    Map<String, Object> export(User user);

    /** Hesap 30 gün sonra silinir; o zamana kadar vazgeçilebilir. */
    Map<String, Object> requestDeletion(User user);

    Map<String, Object> cancelDeletion(User user);

    /** Her gece çalışır: süresi dolan hesapları ve eski izleme linklerini siler. */
    void nightlyCleanup();
}
