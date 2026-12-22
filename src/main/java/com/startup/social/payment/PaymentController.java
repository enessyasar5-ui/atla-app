package com.startup.social.payment;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import com.startup.social.dto.PaymentWebhookRequestDTO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/payments")
class PaymentController {

    private final PaymentWebhooks webhooks;
    private final PaymentWebhookVerifier webhookVerifier;
    private final ObjectMapper objectMapper;
    private final String signatureHeaderName;

    public PaymentController(PaymentWebhooks webhooks,
                             PaymentWebhookVerifier webhookVerifier,
                             ObjectMapper objectMapper,
                             @Value("${app.payments.webhook-signature-header:X-Webhook-Signature}") String signatureHeaderName) {
        this.webhooks = webhooks;
        this.webhookVerifier = webhookVerifier;
        this.objectMapper = objectMapper;
        this.signatureHeaderName = signatureHeaderName;
    }

    /**
     * Ödeme sağlayıcısı webhook'u. Kimlik doğrulaması JWT ile değil imza ile yapılır:
     * imza yoksa/yanlışsa 401, gizli anahtar tanımlı değilse uç kapalıdır (503).
     */
    @PostMapping("/webhooks/iyzico")
    public ResponseEntity<Map<String, String>> webhook(@RequestBody String rawBody,
                                                       @RequestHeader Map<String, String> headers) {
        if (!webhookVerifier.isEnabled()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of("status", "disabled"));
        }
        String signature = headers.entrySet().stream()
                .filter(entry -> entry.getKey().equalsIgnoreCase(signatureHeaderName))
                .map(Map.Entry::getValue)
                .findFirst()
                .orElse(null);
        if (!webhookVerifier.verify(rawBody, signature)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("status", "invalid-signature"));
        }

        PaymentWebhookRequestDTO request;
        try {
            request = objectMapper.readValue(rawBody, PaymentWebhookRequestDTO.class);
        } catch (JacksonException ex) {
            return ResponseEntity.badRequest().body(Map.of("status", "invalid-body"));
        }
        webhooks.handle(request);
        return ResponseEntity.ok(Map.of("status", "processed"));
    }
}
