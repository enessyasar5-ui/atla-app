package com.startup.social.feature.push;

import tools.jackson.databind.ObjectMapper;
import com.startup.social.config.FeatureFlags;
import com.startup.social.entity.User;
import com.startup.social.exception.BadRequestException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.net.URI;
import java.security.interfaces.ECPrivateKey;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Web Push bildirimleri (özellik: push). VAPID anahtarları .env'den gelir:
 * APP_PUSH_VAPID_PUBLIC_KEY / APP_PUSH_VAPID_PRIVATE_KEY / APP_PUSH_SUBJECT (mailto:...).
 * Anahtar yoksa bildirimler sessizce kapalıdır. Anahtar üretmek: scripts/generate-vapid-keys.py
 */
@Service
public class PushService {

    static final String FEATURE = "push";
    private static final Logger LOGGER = LoggerFactory.getLogger(PushService.class);

    private final PushSubscriptionRepository repository;
    private final FeatureFlags featureFlags;
    private final ObjectMapper objectMapper;
    private final String publicKey;
    private final String subject;
    private final ECPrivateKey privateKey;
    private final RestClient restClient;

    public PushService(PushSubscriptionRepository repository,
                       FeatureFlags featureFlags,
                       ObjectMapper objectMapper,
                       @Value("${app.push.vapid-public-key:}") String publicKey,
                       @Value("${app.push.vapid-private-key:}") String privateKey,
                       @Value("${app.push.subject:mailto:destek@atla.app}") String subject) {
        this.repository = repository;
        this.featureFlags = featureFlags;
        this.objectMapper = objectMapper;
        this.publicKey = publicKey == null ? "" : publicKey.trim();
        this.subject = subject;
        ECPrivateKey parsed = null;
        if (!this.publicKey.isBlank() && privateKey != null && !privateKey.isBlank()) {
            try {
                parsed = WebPushCrypto.decodePrivateKey(privateKey);
            } catch (Exception exception) {
                LOGGER.warn("VAPID private key could not be read; push disabled");
            }
        }
        this.privateKey = parsed;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5_000);
        factory.setReadTimeout(10_000);
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    public boolean configured() {
        return privateKey != null && featureFlags.isEnabled(FEATURE);
    }

    public String publicKey() {
        return configured() ? publicKey : null;
    }

    @Transactional
    public void subscribe(User user, String endpoint, String p256dh, String auth) {
        featureFlags.require(FEATURE);
        if (endpoint == null || !endpoint.startsWith("https://") || p256dh == null || auth == null) {
            throw new BadRequestException("INVALID_SUBSCRIPTION", "Geçersiz bildirim aboneliği");
        }
        PushSubscription subscription = repository.findByEndpoint(endpoint).orElseGet(PushSubscription::new);
        subscription.setUser(user);
        subscription.setEndpoint(endpoint);
        subscription.setP256dh(p256dh);
        subscription.setAuth(auth);
        subscription.setCreatedAt(LocalDateTime.now());
        repository.save(subscription);
    }

    @Transactional
    public void unsubscribe(User user, String endpoint) {
        repository.findByEndpoint(endpoint)
                .filter(subscription -> subscription.getUser().getId().equals(user.getId()))
                .ifPresent(repository::delete);
    }

    /**
     * Kullanıcının tüm cihazlarına bildirim. Arka planda çalışır; hata akışı bozmaz.
     * @param tag aynı etiketli eski bildirimin yerine geçer (ör. "approach-42")
     */
    @Async
    @Transactional
    public void notifyUser(Long userId, String title, String body, String url, String tag) {
        if (!configured() || userId == null) {
            return;
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("title", title);
        payload.put("body", body);
        payload.put("url", url == null ? "/transport" : url);
        payload.put("tag", tag);
        byte[] json;
        try {
            json = objectMapper.writeValueAsBytes(payload);
        } catch (Exception exception) {
            return;
        }
        for (PushSubscription subscription : repository.findAllByUser_Id(userId)) {
            send(subscription, json);
        }
    }

    private void send(PushSubscription subscription, byte[] json) {
        try {
            URI endpoint = URI.create(subscription.getEndpoint());
            String audience = endpoint.getScheme() + "://" + endpoint.getHost();
            String jwt = WebPushCrypto.vapidJwt(audience, subject, Instant.now().plusSeconds(12 * 3600).getEpochSecond(), privateKey);
            byte[] body = WebPushCrypto.encrypt(json, subscription.getP256dh(), subscription.getAuth());
            restClient.post()
                    .uri(endpoint)
                    .header("TTL", "300")
                    .header("Urgency", "high")
                    .header("Content-Encoding", "aes128gcm")
                    .header("Content-Type", "application/octet-stream")
                    .header("Authorization", "vapid t=" + jwt + ", k=" + publicKey)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException exception) {
            HttpStatusCode status = exception.getStatusCode();
            if (status.value() == 404 || status.value() == 410) {
                repository.delete(subscription); // tarayıcı aboneliği bitti
            } else {
                LOGGER.warn("Push send failed with HTTP {}", status.value());
            }
        } catch (Exception exception) {
            LOGGER.warn("Push send failed: {}", exception.getMessage());
        }
    }
}
