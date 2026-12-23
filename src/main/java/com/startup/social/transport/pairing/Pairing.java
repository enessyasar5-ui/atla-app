package com.startup.social.transport.pairing;

import com.startup.social.entity.User;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Kim kiminle yolculuk edebilir: engelleme ve "sürekli aynı ikili olmasın" kuralı. user_blocks tablosunun sahibi.
 */
public interface Pairing {

    enum Fit {
        OK,
        /** Son günlerde birkaç kez birlikte gittiler: öneride en sona düşer. */
        OFTEN,
        /** Çok sık birlikte gittiler: yalnızca başka uygun sürücü yoksa önerilir. */
        TOO_OFTEN,
        /** Biri diğerini engelledi (hangisi olduğu kimseye söylenmez). */
        BLOCKED;

        public boolean allowed() {
            return this == OK || this == OFTEN;
        }
    }

    record BlockedPerson(Long id, String firstName, LocalDateTime since) {
    }

    /** Birlikte bir yolculuk talebi olan karşı tarafı engeller. Kişi numarasıyla engellenemez: kimse numara deneyip isim öğrenmesin. */
    BlockedPerson block(User user, Long rideRequestId);

    void unblock(User user, Long blockId);

    List<BlockedPerson> blockedBy(User user);

    // --- diğer ulaşım modülleri için

    Fit between(Long passengerId, Long driverId);

    Map<Long, Fit> withDrivers(Long passengerId, Collection<Long> driverIds);

    /** Engellediği ve onu engelleyen herkes. */
    Set<Long> blockedWith(Long userId);
}
