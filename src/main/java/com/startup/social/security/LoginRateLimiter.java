package com.startup.social.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Bagimliliksiz, bellek-ici basarisiz deneme sayaci (sabit pencere). Anahtar turunu cagiran
 * belirler ("ip:..." veya "pair:ip|email"); esik her cagrida verilir.
 *
 * Bellek guvenligi: kayit sayisi {@code maxEntries} ile sinirlidir ve suresi dolan kayitlar
 * dakikada bir temizlenir. Rastgele e-postalarla bombardiman bellegi sisiremez; sinir dolarsa
 * yeni anahtar acilmaz (o anahtar icin sayim yapilmaz) ve uyari loglanir.
 *
 * Not: Tek sunucu icin. Birden fazla sunucuya cikilirsa Redis gibi paylasimli depoya tasinmali.
 */
@Component
public class LoginRateLimiter {

    private static final Logger log = LoggerFactory.getLogger(LoginRateLimiter.class);

    private static final class Window {
        long windowStart;
        int count;

        Window(long start) {
            this.windowStart = start;
        }
    }

    private final Map<String, Window> windows = new ConcurrentHashMap<>();
    private final long windowMs;
    private final int maxEntries;
    private volatile long lastCapWarning;

    public LoginRateLimiter(@Value("${app.security.login.window-minutes:15}") long windowMinutes,
                            @Value("${app.security.login.max-tracked-keys:100000}") int maxEntries) {
        this.windowMs = Math.max(1, windowMinutes) * 60_000L;
        this.maxEntries = Math.max(1000, maxEntries);
    }

    public boolean isBlocked(String key, int maxFailures) {
        Window w = windows.get(key);
        if (w == null) {
            return false;
        }
        synchronized (w) {
            if (System.currentTimeMillis() - w.windowStart > windowMs) {
                return false; // pencere doldu, blok kalkti
            }
            return w.count >= maxFailures;
        }
    }

    public void recordFailure(String key) {
        long now = System.currentTimeMillis();
        Window w = windows.get(key);
        if (w == null) {
            if (windows.size() >= maxEntries) {
                purgeExpired();
                if (windows.size() >= maxEntries) {
                    warnCapReached(now);
                    return;
                }
            }
            w = windows.computeIfAbsent(key, k -> new Window(now));
        }
        synchronized (w) {
            if (now - w.windowStart > windowMs) {
                w.windowStart = now;
                w.count = 0;
            }
            w.count++;
        }
    }

    /**
     * Denemeyi sayar ve izin verir; sınır dolduysa saymadan reddeder. Denetim ve sayım tek adımdır: önce
     * {@link #isBlocked}, sonra {@link #recordFailure} çağırmak aynı anda gelen isteklerin hepsini geçirir.
     */
    public boolean tryAcquire(String key, int max) {
        long now = System.currentTimeMillis();
        if (windows.size() >= maxEntries && !windows.containsKey(key)) {
            purgeExpired();
            if (windows.size() >= maxEntries) {
                warnCapReached(now);
                return true;
            }
        }
        boolean[] allowed = {false};
        windows.compute(key, (k, existing) -> {
            Window w = existing == null ? new Window(now) : existing;
            synchronized (w) {
                if (now - w.windowStart > windowMs) {
                    w.windowStart = now;
                    w.count = 0;
                }
                if (w.count < max) {
                    w.count++;
                    allowed[0] = true;
                }
            }
            return w;
        });
        return allowed[0];
    }

    /** {@link #tryAcquire} ile sayılan denemeyi geri alır (deneme başarılıydı). */
    public void release(String key) {
        windows.computeIfPresent(key, (k, w) -> {
            synchronized (w) {
                w.count = Math.max(0, w.count - 1);
                return w.count == 0 ? null : w;
            }
        });
    }

    public void reset(String key) {
        windows.remove(key);
    }

    /** Suresi dolan kayitlari siler. Zamanlayici dakikada bir cagirir; sinir dolunca da cagrilir. */
    @Scheduled(fixedDelayString = "${app.security.login.purge-interval-ms:60000}")
    public void purgeExpired() {
        long now = System.currentTimeMillis();
        windows.entrySet().removeIf(e -> {
            synchronized (e.getValue()) {
                return now - e.getValue().windowStart > windowMs;
            }
        });
    }

    int trackedKeys() {
        return windows.size();
    }

    private void warnCapReached(long now) {
        if (now - lastCapWarning > 60_000L) {
            lastCapWarning = now;
            log.warn("Giris sayaci siniri ({}) doldu; yeni anahtarlar gecici olarak sayilmiyor. Olasi saldiri.", maxEntries);
        }
    }
}
