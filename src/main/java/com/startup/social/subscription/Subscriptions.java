package com.startup.social.subscription;

import com.startup.social.dto.SubscriptionCheckoutResponseDTO;
import com.startup.social.dto.SubscriptionPlanResponseDTO;
import com.startup.social.entity.User;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Yolcu aboneliği: planlar, satın alma ve "şu an geçerli mi?" sorusu.
 * subscription_plans, subscriptions ve subscription_transactions tablolarının sahibi.
 */
public interface Subscriptions {

    List<SubscriptionPlanResponseDTO> plans();

    /** Ödemeyi başlatır. Süre ancak ödeme gelince işlemeye başlar. */
    SubscriptionCheckoutResponseDTO startCheckout(User user, Long planId);

    /** Geçerli aboneliğin bitişi; abonelik yoksa ya da dolduysa boş. */
    Optional<LocalDateTime> activeUntil(Long userId);
}
