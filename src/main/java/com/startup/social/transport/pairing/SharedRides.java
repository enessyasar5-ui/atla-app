package com.startup.social.transport.pairing;

import com.startup.social.entity.User;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;

/** Kuralların geçmiş yolculuklar hakkında bilmesi gerekenler. Bunu talep modülü sağlar; bu modül onu tanımaz. */
public interface SharedRides {

    /** Sürücü başına, bu tarihten sonra birlikte tamamlanan yolculuk sayısı. */
    Map<Long, Integer> completedWithDrivers(Long passengerId, LocalDateTime since);

    /** Kişi bu talebin yolcusu ya da sürücüsüyse karşı taraf; değilse boş. */
    Optional<User> otherPerson(Long userId, Long rideRequestId);
}
