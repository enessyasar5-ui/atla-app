package com.startup.social.account;

import com.startup.social.entity.User;

import java.time.LocalDateTime;
import java.util.List;

/** Kullanıcılar. users tablosunun sahibi; başka hiçbir modüle bağlı değildir. */
public interface Accounts {

    /** Giriş yapmış kişi. Yalnızca okumak için: değiştirmek isteyen önce {@link #lock} ile kilitler. */
    User current();

    /**
     * Kişiyi kilitleyerek yeniden okur; dönen nesnede yapılan değişiklik işlem bitince kaydedilir. Çağıranın
     * işlemi (transaction) içinde çalışır. Böylece eski bir kopya, arada verilen puanın ya da onayın üstüne yazılmaz.
     */
    User lock(Long userId);

    /** Yolcu durağa gelmedi. */
    void addNoShow(Long userId);

    /** Hesabının silinmesini bu tarihten önce istemiş kişiler. */
    List<Long> askedForDeletionBefore(LocalDateTime cutoff);
}
