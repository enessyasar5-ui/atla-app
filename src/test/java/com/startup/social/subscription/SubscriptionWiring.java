package com.startup.social.subscription;

import com.startup.social.repository.SubscriptionPlanRepository;
import com.startup.social.repository.SubscriptionRepository;
import com.startup.social.repository.SubscriptionTransactionRepository;

import static org.mockito.Mockito.mock;

/** Birim testleri için: modülü Spring olmadan kurar. */
public final class SubscriptionWiring {

    private SubscriptionWiring() {
    }

    public static Subscriptions subscriptions(SubscriptionRepository subscriptions) {
        return new SubscriptionService(mock(SubscriptionPlanRepository.class), subscriptions, mock(SubscriptionTransactionRepository.class));
    }
}
