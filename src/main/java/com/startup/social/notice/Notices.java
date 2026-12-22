package com.startup.social.notice;

import com.startup.social.entity.User;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Uygulamanın tek bir kişiye haberi ("başvurun onaylandı"). Her haber profilde görünür; telefona bildirim
 * ayrıca denenir, gitmese de haber kaybolmaz. user_notices tablosunun sahibi.
 */
public interface Notices {

    enum Kind {
        DRIVER_APPROVED("Sürücü başvurun onaylandı", "Artık rota ilan edebilirsin."),
        DRIVER_REJECTED("Sürücü başvurun onaylanmadı", "Bilgilerini kontrol edip yeniden başvurabilirsin."),
        DRIVER_SUSPENDED("Sürücülüğün durduruldu", "Şimdilik rota ilan edemezsin."),
        STOP_OPENED("Haklıydın, durak yerini açtık", "Bildirdiğin yerde artık kendi durağını seçebilirsin."),
        STOP_STAYS_CLOSED("Bildirdiğin yeri inceledik", "Araç için güvenli değil, kapalı kalıyor."),
        HAZARD_CONFIRMED("Bildirimin için teşekkürler", "Bildirdiğin yerde artık yolcu alınmıyor."),
        REPORT_CLOSED("Şikâyetini inceledik", "Bildirdiğin için teşekkürler."),
        COMPANY_LEFT("Şirket üyeliğin sona erdi", "Bireysel olarak kullanmaya devam edebilirsin.");

        final String title;
        final String body;

        Kind(String title, String body) {
            this.title = title;
            this.body = body;
        }
    }

    record NoticeView(Long id, String kind, String title, String body, LocalDateTime createdAt, boolean read) {
    }

    void send(User user, Kind kind);

    /** En yeni 20 haber. */
    List<NoticeView> latest(User user);

    void markAllRead(User user);

    /** Hesabı silinen kişinin haberleri silinir. */
    void forget(Long userId);
}
