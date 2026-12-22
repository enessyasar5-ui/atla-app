package com.startup.social.subscription;

import com.startup.social.payment.PaymentMessage;
import com.startup.social.payment.PaymentTarget;
import com.startup.social.exception.NotFoundException;

import com.startup.social.dto.SubscriptionPlanResponseDTO;
import com.startup.social.dto.SubscriptionCheckoutResponseDTO;
import com.startup.social.entity.PaymentStatus;
import com.startup.social.entity.Subscription;
import com.startup.social.entity.SubscriptionPlan;
import com.startup.social.entity.SubscriptionTransaction;
import com.startup.social.entity.User;
import com.startup.social.repository.SubscriptionPlanRepository;
import com.startup.social.repository.SubscriptionRepository;
import com.startup.social.repository.SubscriptionTransactionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
class SubscriptionService implements Subscriptions, PaymentTarget {

    private final SubscriptionPlanRepository subscriptionPlanRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final SubscriptionTransactionRepository subscriptionTransactionRepository;

    SubscriptionService(SubscriptionPlanRepository subscriptionPlanRepository,
                               SubscriptionRepository subscriptionRepository,
                               SubscriptionTransactionRepository subscriptionTransactionRepository) {
        this.subscriptionPlanRepository = subscriptionPlanRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.subscriptionTransactionRepository = subscriptionTransactionRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public List<SubscriptionPlanResponseDTO> plans() {
        return subscriptionPlanRepository.findAllByActiveTrueOrderByPriceAsc().stream()
                .map(this::toPlanResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public SubscriptionCheckoutResponseDTO startCheckout(User user, Long planId) {
        SubscriptionPlan plan = subscriptionPlanRepository.findById(planId)
                .orElseThrow(() -> new NotFoundException("Subscription plan not found with id: " + planId));

        Subscription subscription = new Subscription();
        subscription.setUser(user);
        subscription.setPlan(plan);
        subscription.setStatus("PENDING_PAYMENT");
        // Ödeme gelmeden süre işlemez: gerçek başlangıç ve bitiş apply içinde, ödeme onaylanınca yazılır.
        LocalDateTime now = LocalDateTime.now();
        subscription.setStartDate(now);
        subscription.setEndDate(now);
        Subscription savedSubscription = subscriptionRepository.save(subscription);

        SubscriptionTransaction transaction = new SubscriptionTransaction();
        transaction.setSubscription(savedSubscription);
        transaction.setPaymentProvider("IYZICO_CHECKOUT_FORM");
        transaction.setConversationId(UUID.randomUUID().toString());
        transaction.setStatus(PaymentStatus.REQUIRES_ACTION);
        transaction.setPaidPrice(plan.getPrice());
        // Sahte ödeme sayfası adresi: iç eşleştirme anahtarını (conversationId) içermez.
        transaction.setCheckoutUrl("https://sandbox.iyzico.com/mock-checkout/subscription/" + UUID.randomUUID());
        transaction.setCreatedAt(LocalDateTime.now());
        subscriptionTransactionRepository.save(transaction);

        SubscriptionCheckoutResponseDTO response = new SubscriptionCheckoutResponseDTO();
        response.setSubscriptionId(savedSubscription.getId());
        response.setStatus(transaction.getStatus().name());
        response.setCheckoutUrl(transaction.getCheckoutUrl());
        return response;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<LocalDateTime> activeUntil(Long userId) {
        return subscriptionRepository.findFirstByUserIdAndStatusOrderByEndDateDesc(userId, "ACTIVE")
                .map(Subscription::getEndDate)
                .filter(end -> end.isAfter(LocalDateTime.now()));
    }

    @Override
    @Transactional
    public boolean apply(PaymentMessage message) {
        Optional<SubscriptionTransaction> payment = subscriptionTransactionRepository.findByConversationIdForUpdate(message.conversationId());
        payment.filter(transaction -> !message.alreadyApplied(transaction.getStatus()))
                .ifPresent(transaction -> settle(transaction, message));
        return payment.isPresent();
    }

    private void settle(SubscriptionTransaction transaction, PaymentMessage message) {
        message.requireAmount(transaction.getPaidPrice());
        transaction.setStatus(message.status());

        Subscription subscription = transaction.getSubscription();
        if (message.succeeded()) {
            // Süre ödeme gelince başlar. Hâlâ geçerli abonelik varsa onun bitişine eklenir (erken yenileyen gün kaybetmez).
            LocalDateTime start = activeUntil(subscription.getUser().getId()).orElseGet(LocalDateTime::now);
            subscription.setStartDate(start);
            subscription.setEndDate(subscription.getPlan().periodEnd(start));
            subscription.setStatus("ACTIVE");
        } else {
            subscription.setStatus("PAYMENT_FAILED");
        }
    }

    private SubscriptionPlanResponseDTO toPlanResponse(SubscriptionPlan plan) {
        SubscriptionPlanResponseDTO dto = new SubscriptionPlanResponseDTO();
        dto.setId(plan.getId());
        dto.setName(plan.getName());
        dto.setIntervalType(plan.getIntervalType());
        dto.setPrice(plan.getPrice());
        return dto;
    }
}
