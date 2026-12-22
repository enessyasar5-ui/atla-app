package com.startup.social.event;

import com.startup.social.dto.PaymentInitResponseDTO;
import com.startup.social.dto.ReservationResponseDTO;
import com.startup.social.entity.User;

import java.util.List;

/**
 * Etkinlikte yer ayırma, ödeme ve iptal. reservations ve payment_transactions tablolarının sahibi.
 * Kilit sırası her yerde aynıdır: etkinlik ya da ödeme satırı, sonra rezervasyon.
 */
public interface Reservations {

    ReservationResponseDTO reserve(User user, Long eventId, Long packageId, boolean arrivalByCar);

    /** Yer geri açılır. İade hakkı varsa ve iade gönderilemiyorsa tutar "bekliyor" görünür. */
    ReservationResponseDTO cancel(User user, Long id);

    PaymentInitResponseDTO startCheckout(User user, Long id);

    ReservationResponseDTO get(User user, Long id);

    List<ReservationResponseDTO> list(User user);
}
