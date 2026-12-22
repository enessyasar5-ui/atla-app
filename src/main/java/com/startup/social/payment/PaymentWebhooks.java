package com.startup.social.payment;

import com.startup.social.dto.PaymentWebhookRequestDTO;
import com.startup.social.entity.PaymentStatus;
import com.startup.social.exception.BadRequestException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

/** Bildirimi sahibine ulaştırır. */
@Service
class PaymentWebhooks {

    private static final Logger log = LoggerFactory.getLogger(PaymentWebhooks.class);

    private final List<PaymentTarget> targets;

    PaymentWebhooks(List<PaymentTarget> targets) {
        this.targets = targets;
    }

    @Transactional
    public void handle(PaymentWebhookRequestDTO request) {
        if (request.getConversationId() == null || request.getStatus() == null) {
            throw new BadRequestException("Webhook conversationId ve status içermelidir");
        }
        PaymentMessage message = new PaymentMessage(request.getConversationId(), finalStatus(request.getStatus()),
                request.getPaidPrice(), request.getProviderPaymentId());
        for (PaymentTarget target : targets) {
            if (target.apply(message)) {
                return;
            }
        }
        log.warn("Ödeme bildirimi hiçbir ödeme kaydıyla eşleşmedi");
    }

    private static PaymentStatus finalStatus(String raw) {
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
}
