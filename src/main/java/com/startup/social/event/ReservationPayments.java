package com.startup.social.event;

import com.startup.social.dto.PaymentInitResponseDTO;
import com.startup.social.entity.PaymentPurpose;
import com.startup.social.entity.PaymentStatus;
import com.startup.social.entity.PaymentTransaction;
import com.startup.social.entity.Reservation;
import com.startup.social.entity.ReservationStatus;
import com.startup.social.exception.NotFoundException;
import com.startup.social.payment.PaymentMessage;
import com.startup.social.payment.PaymentTarget;
import com.startup.social.payment.RefundGateway;
import com.startup.social.repository.PaymentTransactionRepository;
import com.startup.social.repository.ReservationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

/** Etkinlik yerinin parası: ödeme sayfası, sağlayıcının bildirimi ve iade. Çağıranın işlemi içinde çalışır. */
@Component
class ReservationPayments implements PaymentTarget {

    /** İptalde geri giden ve gönderilemediği için bekleyen tutar. */
    record Refund(BigDecimal sent, BigDecimal waiting) {
        static final Refund NONE = new Refund(BigDecimal.ZERO, BigDecimal.ZERO);
    }

    private static final Logger log = LoggerFactory.getLogger(ReservationPayments.class);

    private final PaymentTransactionRepository paymentTransactionRepository;
    private final ReservationRepository reservationRepository;
    private final RefundGateway refundGateway;

    ReservationPayments(PaymentTransactionRepository paymentTransactionRepository,
                        ReservationRepository reservationRepository,
                        RefundGateway refundGateway) {
        this.paymentTransactionRepository = paymentTransactionRepository;
        this.reservationRepository = reservationRepository;
        this.refundGateway = refundGateway;
    }

    PaymentInitResponseDTO start(Reservation reservation) {
        PaymentTransaction transaction = paymentTransactionRepository.findByReservationId(reservation.getId())
                .filter(existing -> existing.getStatus() == PaymentStatus.REQUIRES_ACTION)
                .orElseGet(() -> createEventTransaction(reservation));
        return toResponse(transaction, reservation.getId());
    }

    Optional<PaymentTransaction> lockFor(Long reservationId) {
        return paymentTransactionRepository.findByReservationIdForUpdate(reservationId);
    }

    /** Ödenmiş tutarı geri gönderir; gönderilemezse ödeme "başarılı" kalır ki iade unutulmasın. */
    Refund refund(Optional<PaymentTransaction> payment) {
        if (payment.isEmpty() || payment.get().getStatus() != PaymentStatus.SUCCEEDED) {
            return Refund.NONE;
        }
        PaymentTransaction transaction = payment.get();
        BigDecimal amount = transaction.getPaidPrice() == null ? BigDecimal.ZERO : transaction.getPaidPrice();
        if (!refundGateway.refund(transaction, amount)) {
            return new Refund(BigDecimal.ZERO, amount);
        }
        transaction.setStatus(PaymentStatus.REFUNDED);
        return new Refund(amount, BigDecimal.ZERO);
    }

    @Override
    public boolean apply(PaymentMessage message) {
        Optional<PaymentTransaction> payment = paymentTransactionRepository.findByConversationIdForUpdate(message.conversationId());
        payment.filter(transaction -> !message.alreadyApplied(transaction.getStatus()))
                .ifPresent(transaction -> settle(transaction, message));
        return payment.isPresent();
    }

    private void settle(PaymentTransaction transaction, PaymentMessage message) {
        message.requireAmount(transaction.getPaidPrice());
        transaction.setStatus(message.status());
        transaction.setProviderPaymentId(message.providerPaymentId());
        if (transaction.getReservation() == null) {
            return;
        }
        Reservation reservation = reservationRepository.findByIdForUpdate(transaction.getReservation().getId())
                .orElseThrow(() -> new NotFoundException("Reservation not found for payment"));
        if (reservation.getStatus() == ReservationStatus.AWAITING_PAYMENT) {
            reservation.setStatus(message.succeeded() ? ReservationStatus.CONFIRMED : ReservationStatus.PAYMENT_FAILED);
        } else if (message.succeeded()) {
            // Yer bu arada bırakıldı (iptal / başarısız ödeme) ve başkasına verilmiş olabilir: rezervasyon geri açılmaz.
            log.error("İADE GEREKLİ: ödeme {} başarılı ama rezervasyon {} durumu {}",
                    transaction.getId(), reservation.getId(), reservation.getStatus());
        }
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
