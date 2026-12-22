package com.startup.social.service;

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
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class SubscriptionService {

    private final SubscriptionPlanRepository subscriptionPlanRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final SubscriptionTransactionRepository subscriptionTransactionRepository;

    public SubscriptionService(SubscriptionPlanRepository subscriptionPlanRepository,
                               SubscriptionRepository subscriptionRepository,
                               SubscriptionTransactionRepository subscriptionTransactionRepository) {
        this.subscriptionPlanRepository = subscriptionPlanRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.subscriptionTransactionRepository = subscriptionTransactionRepository;
    }

    public List<SubscriptionPlanResponseDTO> listPlans() {
        return subscriptionPlanRepository.findAllByActiveTrueOrderByPriceAsc().stream()
                .map(this::toPlanResponse)
                .collect(Collectors.toList());
    }

    @Transactional
    public SubscriptionCheckoutResponseDTO initializeCheckout(User user, Long planId) {
        SubscriptionPlan plan = subscriptionPlanRepository.findById(planId)
                .orElseThrow(() -> new NotFoundException("Subscription plan not found with id: " + planId));

        Subscription subscription = new Subscription();
        subscription.setUser(user);
        subscription.setPlan(plan);
        subscription.setStatus("PENDING_PAYMENT");
        // Ödeme gelmeden süre işlemez: gerçek başlangıç ve bitiş PaymentService'te, ödeme onaylanınca yazılır.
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

    private SubscriptionPlanResponseDTO toPlanResponse(SubscriptionPlan plan) {
        SubscriptionPlanResponseDTO dto = new SubscriptionPlanResponseDTO();
        dto.setId(plan.getId());
        dto.setName(plan.getName());
        dto.setIntervalType(plan.getIntervalType());
        dto.setPrice(plan.getPrice());
        return dto;
    }
}
