package com.startup.social.payment;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;

/**
 * Geçici/genel doğrulayıcı: imza = hex(HMAC-SHA256(gizliAnahtar, hamGövde)).
 * iyzico bağlanırken iyzico'nun kendi imza formatına göre değiştirilecek (TODO: iyzico).
 * Gizli anahtar tanımlı değilse webhook tamamen kapalıdır.
 */
@Component
class HmacSha256WebhookVerifier implements PaymentWebhookVerifier {

    private final byte[] secret;

    HmacSha256WebhookVerifier(@Value("${app.payments.webhook-secret:}") String secret) {
        this.secret = secret == null ? new byte[0] : secret.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    public boolean isEnabled() {
        return secret.length >= 32;
    }

    @Override
    public boolean verify(String rawBody, String signatureHeader) {
        if (!isEnabled() || rawBody == null || signatureHeader == null || signatureHeader.isBlank()) {
            return false;
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            byte[] expected = mac.doFinal(rawBody.getBytes(StandardCharsets.UTF_8));
            byte[] provided = HexFormat.of().parseHex(signatureHeader.trim().toLowerCase());
            // Sabit zamanlı karşılaştırma: zamanlama saldırısıyla imza tahmin edilemesin.
            return MessageDigest.isEqual(expected, provided);
        } catch (IllegalArgumentException | GeneralSecurityException ex) {
            return false;
        }
    }
}
