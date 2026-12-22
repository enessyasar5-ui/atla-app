package com.startup.social.payment;

import com.startup.social.entity.PaymentStatus;
import com.startup.social.exception.ConflictException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;

/**
 * İmzası doğrulanmış ödeme bildirimi. Sağlayıcı aynı bildirimi birden çok kez, geç ya da ters sırayla gönderebilir;
 * bu yüzden ne yapılacağına buradaki iki kural karar verir.
 */
public record PaymentMessage(String conversationId, PaymentStatus status, BigDecimal paidPrice, String providerPaymentId) {

    private static final Logger log = LoggerFactory.getLogger(PaymentMessage.class);

    public boolean succeeded() {
        return status == PaymentStatus.SUCCEEDED;
    }

    /** Sonuçlanmış ödeme bir daha değişmez; tekrar gelen bildirim yok sayılır. */
    public boolean alreadyApplied(PaymentStatus current) {
        return current == PaymentStatus.SUCCEEDED || current == PaymentStatus.REFUNDED || current == status;
    }

    /** Başarılı bildirimin tutarı bizdeki tutarla aynı olmalı. */
    public void requireAmount(BigDecimal expected) {
        if (!succeeded()) {
            return;
        }
        if (paidPrice == null || expected == null || paidPrice.compareTo(expected) != 0) {
            log.error("Ödeme tutarı uyuşmuyor: beklenen {}, bildirilen {}", expected, paidPrice);
            throw new ConflictException("PAYMENT_AMOUNT_MISMATCH", "Bildirilen tutar beklenen tutarla aynı değil");
        }
    }
}
