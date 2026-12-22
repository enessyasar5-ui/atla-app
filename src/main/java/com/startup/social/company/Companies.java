package com.startup.social.company;

import com.startup.social.entity.User;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Şirketler ve üyelik. Şirket yolculuğu abonelik istemediği için üyelik para değerindedir:
 * yalnızca geçerli bir davet koduyla kazanılır ve şirketten ayrılınca biter.
 */
public interface Companies {

    record CompanyView(Long id, String name) {
    }

    record InviteView(Long id, String code, int maxUses, int usedCount, LocalDateTime expiresAt, boolean usable) {
    }

    record MemberView(Long userId, String fullName) {
    }

    /** Çalışan kodu yazar ve şirketin üyesi olur. */
    CompanyView join(User user, String code);

    // --- yönetici

    List<CompanyView> list();

    CompanyView create(String name);

    InviteView invite(Long companyId, Integer maxUses, Integer validDays);

    List<InviteView> invites(Long companyId);

    /** Kod artık kimseyi almaz; daha önce katılanlar kalır. */
    InviteView revoke(Long inviteId);

    List<MemberView> members(Long companyId);

    /** Şirketten ayrılan kişi: şirket yolculukları ve etkinlikleri hemen kapanır. */
    void remove(Long companyId, Long userId);

    /** Hesabı silinen kişi varsa şirketinden çıkarılır. */
    void forget(Long userId);
}
