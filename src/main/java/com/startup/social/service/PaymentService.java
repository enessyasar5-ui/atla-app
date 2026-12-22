package com.startup.social.service;

import com.startup.social.exception.BadRequestException;
import com.startup.social.exception.NotFoundException;
import com.startup.social.exception.ForbiddenException;
import com.startup.social.exception.ConflictException;

import com.startup.social.dto.PaymentInitResponseDTO;
import com.startup.social.dto.PaymentWebhookRequestDTO;
import com.startup.social.entity.PaymentPurpose;
import com.startup.social.entity.PaymentStatus;
import com.startup.social.entity.PaymentTransaction;
import com.startup.social.entity.Reservation;
import com.startup.social.entity.ReservationStatus;
import com.startup.social.entity.Subscription;
import com.startup.social.entity.SubscriptionTransaction;
import com.startup.social.entity.User;
import com.startup.social.repository.PaymentTransactionRepository;
import com.startup.social.repository.ReservationRepository;
import com.startup.social.repository.SubscriptionRepository;
import com.startup.social.repository.SubscriptionTransactionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final PaymentTransactionRepository paymentTransactionRepository;
    private final ReservationRepository reservationRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final SubscriptionTransactionRepository subscriptionTransactionRepository;

    public PaymentService(PaymentTransactionRepository paymentTransactionRepository,
                          ReservationRepository reservationRepository,
                          SubscriptionRepository subscriptionRepository,
                          SubscriptionTransactionRepository subscriptionTransactionRepository) {
        this.paymentTransactionRepository = paymentTransactionRepository;
        this.reservationRepository = reservationRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.subscriptionTransactionRepository = subscriptionTransactionRepository;
    }

    @Transactional
    public PaymentInitResponseDTO initializeEventCheckout(User user, Long reservationId) {
        Reservation reservation = reservationRepository.findById(reservationId)
                .orElseThrow(() -> new NotFoundException("Reservation not found with id: " + reservationId));

        if (!reservation.getUser().getId().equals(user.getId())) {
            throw new ForbiddenException("You can only initialize payment for your own reservation");
        }

        if (reservation.getStatus() != ReservationStatus.AWAITING_PAYMENT) {
            throw new ConflictException("This reservation does not require payment");
        }

        PaymentTransaction transaction = paymentTransactionRepository.findByReservationId(reservationId)
                .filter(existing -> existing.getStatus() == PaymentStatus.REQUIRES_ACTION)
                .orElseGet(() -> createEventTransaction(reservation));

        return toResponse(transaction, reservationId);
    }

    /**
     * İmzası doğrulanmış sağlayıcı bildirimi (controller imzayı kontrol eder).
     * Sağlayıcı aynı bildirimi birden çok kez ya da ters sırayla gönderebilir: sonuçlanmış ödeme bir daha değişmez.
     */
    @Transactional
    public void handlePaymentWebhook(PaymentWebhookRequestDTO request) {
        if (request.getConversationId() == null || request.getStatus() == null) {
            throw new BadRequestException("Webhook conversationId ve status içermelidir");
        }
        PaymentStatus paymentStatus = parseFinalStatus(request.getStatus());

        Optional<PaymentTransaction> eventPayment =
                paymentTransactionRepository.findByConversationIdForUpdate(request.getConversationId());
        if (eventPayment.isPresent()) {
            applyEventPaymentResult(eventPayment.get(), paymentStatus, request);
            return;
        }
        Optional<SubscriptionTransaction> subscriptionPayment =
                subscriptionTransactionRepository.findByConversationIdForUpdate(request.getConversationId());
        if (subscriptionPayment.isPresent()) {
            applySubscriptionPaymentResult(subscriptionPayment.get(), paymentStatus, request);
            return;
        }
        log.warn("Ödeme bildirimi hiçbir ödeme kaydıyla eşleşmedi");
    }

    private void applyEventPaymentResult(PaymentTransaction transaction, PaymentStatus paymentStatus,
                                         PaymentWebhookRequestDTO request) {
        if (alreadyApplied(transaction.getStatus(), paymentStatus)) {
            return;
        }
        requireExpectedAmount(transaction.getPaidPrice(), paymentStatus, request);
        transaction.setStatus(paymentStatus);
        transaction.setProviderPaymentId(request.getProviderPaymentId());
        transaction.setUpdatedAt(LocalDateTime.now());
        paymentTransactionRepository.save(transaction);

        if (transaction.getReservation() == null) {
            return;
        }
        Reservation reservation = reservationRepository.findByIdForUpdate(transaction.getReservation().getId())
                .orElseThrow(() -> new NotFoundException("Reservation not found for payment"));
        if (reservation.getStatus() == ReservationStatus.AWAITING_PAYMENT) {
            reservation.setStatus(paymentStatus == PaymentStatus.SUCCEEDED
                    ? ReservationStatus.CONFIRMED
                    : ReservationStatus.PAYMENT_FAILED);
            reservation.setUpdatedAt(LocalDateTime.now());
            reservationRepository.save(reservation);
        } else if (paymentStatus == PaymentStatus.SUCCEEDED) {
            // Yer bu arada bırakıldı (iptal / başarısız ödeme) ve başkasına verilmiş olabilir: rezervasyon geri açılmaz.
            log.error("İADE GEREKLİ: ödeme {} başarılı ama rezervasyon {} durumu {}",
                    transaction.getId(), reservation.getId(), reservation.getStatus());
        }
    }

    private void applySubscriptionPaymentResult(SubscriptionTransaction transaction, PaymentStatus paymentStatus,
                                                PaymentWebhookRequestDTO request) {
        if (alreadyApplied(transaction.getStatus(), paymentStatus)) {
            return;
        }
        requireExpectedAmount(transaction.getPaidPrice(), paymentStatus, request);
        transaction.setStatus(paymentStatus);
        subscriptionTransactionRepository.save(transaction);

        Subscription subscription = transaction.getSubscription();
        if (paymentStatus == PaymentStatus.SUCCEEDED) {
            // Süre ödeme gelince başlar. Hâlâ geçerli abonelik varsa onun bitişine eklenir (erken yenileyen gün kaybetmez).
            LocalDateTime now = LocalDateTime.now();
            LocalDateTime start = subscriptionRepository
                    .findFirstByUserIdAndStatusOrderByEndDateDesc(subscription.getUser().getId(), "ACTIVE")
                    .map(Subscription::getEndDate)
                    .filter(end -> end.isAfter(now))
                    .orElse(now);
            subscription.setStartDate(start);
            subscription.setEndDate(subscription.getPlan().periodEnd(start));
            subscription.setStatus("ACTIVE");
        } else {
            subscription.setStatus("PAYMENT_FAILED");
        }
        subscriptionRepository.save(subscription);
    }

    /** Tekrar gelen bildirim ya da başarılı/iade edilmiş ödemeden sonra gelen geç bildirim: yok sayılır. */
    private static boolean alreadyApplied(PaymentStatus current, PaymentStatus incoming) {
        return current == PaymentStatus.SUCCEEDED || current == PaymentStatus.REFUNDED || current == incoming;
    }

    private static void requireExpectedAmount(BigDecimal expected, PaymentStatus status, PaymentWebhookRequestDTO request) {
        if (status != PaymentStatus.SUCCEEDED) {
            return;
        }
        if (request.getPaidPrice() == null || expected == null || request.getPaidPrice().compareTo(expected) != 0) {
            log.error("Ödeme tutarı uyuşmuyor: beklenen {}, bildirilen {}", expected, request.getPaidPrice());
            throw new ConflictException("PAYMENT_AMOUNT_MISMATCH", "Bildirilen tutar beklenen tutarla aynı değil");
        }
    }

    private static PaymentStatus parseFinalStatus(String raw) {
        try {
            PaymentStatus status = PaymentStatus.valueOf(raw.trim().toUpperCase(Locale.ROOT));
            if (status == PaymentStatus.SUCCEEDED || status == PaymentStatus.FAILED) {
                return status;
            }
        } catch (IllegalArgumentException ignored) {
            // aşağıda tek tip hata
        }
        throw new BadRequestException("Unsupported payment status: " + raw);
    }

    private PaymentTransaction createEventTransaction(Reservation reservation) {
        PaymentTransaction transaction = new PaymentTransaction();
        transaction.setReservation(reservation);
        transaction.setPaymentProvider("IYZICO_CHECKOUT_FORM");
        transaction.setConversationId(UUID.randomUUID().toString());
        transaction.setStatus(PaymentStatus.REQUIRES_ACTION);
        transaction.setPurpose(PaymentPurpose.EVENT);
        transaction.setPaidPrice(reservation.getAmountToPay());
        // Sahte ödeme sayfası adresi: iç eşleştirme anahtarını (conversationId) içermez.
        transaction.setPaymentPageUrl("https://sandbox.iyzico.com/mock-checkout/" + UUID.randomUUID());
        transaction.setCreatedAt(LocalDateTime.now());
        transaction.setUpdatedAt(LocalDateTime.now());
        return paymentTransactionRepository.save(transaction);
    }

    private PaymentInitResponseDTO toResponse(PaymentTransaction transaction, Long reservationId) {
        PaymentInitResponseDTO response = new PaymentInitResponseDTO();
        response.setReservationId(reservationId);
        response.setPaymentProvider(transaction.getPaymentProvider());
        response.setStatus(transaction.getStatus().name());
        response.setPaymentPageUrl(transaction.getPaymentPageUrl());
        return response;
    }
}
