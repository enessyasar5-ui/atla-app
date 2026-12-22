package com.startup.social.controller;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import com.startup.social.dto.PaymentInitResponseDTO;
import com.startup.social.dto.PaymentWebhookRequestDTO;
import com.startup.social.payment.PaymentWebhookVerifier;
import com.startup.social.service.PaymentService;
import com.startup.social.service.UserService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    private final PaymentService paymentService;
    private final UserService userService;
    private final PaymentWebhookVerifier webhookVerifier;
    private final ObjectMapper objectMapper;
    private final String signatureHeaderName;

    public PaymentController(PaymentService paymentService,
                             UserService userService,
                             PaymentWebhookVerifier webhookVerifier,
                             ObjectMapper objectMapper,
                             @Value("${app.payments.webhook-signature-header:X-Webhook-Signature}") String signatureHeaderName) {
        this.paymentService = paymentService;
        this.userService = userService;
        this.webhookVerifier = webhookVerifier;
        this.objectMapper = objectMapper;
        this.signatureHeaderName = signatureHeaderName;
    }

    @PostMapping("/checkout/init")
    public ResponseEntity<PaymentInitResponseDTO> initCheckout(@RequestParam Long reservationId) {
        return ResponseEntity.ok(paymentService.initializeEventCheckout(userService.getCurrentUser(), reservationId));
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
        paymentService.handlePaymentWebhook(request);
        return ResponseEntity.ok(Map.of("status", "processed"));
    }
}
