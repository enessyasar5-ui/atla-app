package com.startup.social.feature.push;

import com.startup.social.entity.User;

/** Telefona/tarayıcıya bildirim (özellik: push). push_subscriptions tablosunun sahibi. Anahtar yoksa sessizce kapalıdır. */
public interface Pushes {

    /** Bildirim gönderilebiliyor mu? Boşuna mesafe hesabı yapmamak için sorulur. */
    boolean configured();

    /** Tarayıcının abone olmak için istediği açık anahtar; bildirim kapalıysa null. */
    String publicKey();

    void subscribe(User user, String endpoint, String p256dh, String auth);

    void unsubscribe(User user, String endpoint);

    /**
     * Kişinin tüm cihazlarına bildirim. Arka planda çalışır; hatası çağıranı etkilemez, gittiği de garanti değildir.
     * @param tag aynı etiketli eski bildirimin yerine geçer (ör. "approach-42")
     */
    void notifyUser(Long userId, String title, String body, String url, String tag);
}
