package com.startup.social.it;

import com.startup.social.entity.PaymentStatus;
import com.startup.social.entity.PaymentTransaction;
import com.startup.social.entity.Subscription;
import com.startup.social.repository.PaymentTransactionRepository;
import com.startup.social.repository.SubscriptionRepository;
import com.startup.social.repository.SubscriptionTransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Ödeme bildirimi (webhook) ve sonucu: sağlayıcı aynı bildirimi iki kez, ters sırayla ya da yanlış tutarla
 * gönderse bile kimse bedava yer/abonelik almaz ve ödenmemiş iade "yapıldı" diye gösterilmez.
 */
class PaymentWebhookIT extends ApiIT {

    private static final String SECRET = "integration-tests-only-webhook-secret-0123456789"; // it.properties
    private static final String USER_PASSWORD = "Test-Password-123";

    @Autowired
    private PaymentTransactionRepository payments;
    @Autowired
    private SubscriptionTransactionRepository subscriptionPayments;
    @Autowired
    private SubscriptionRepository subscriptions;

    private String token;

    @BeforeEach
    void freshUser() {
        token = loginToken(registerFreshUser(), USER_PASSWORD);
    }

    @Test
    void unsignedOrWronglySignedWebhookIsRejected() {
        String body = JSON.writeValueAsString(Map.of("conversationId", "x", "status", "SUCCEEDED"));
        assertEquals(401, send("POST", "/api/payments/webhooks/iyzico", null, body, Map.of()).status());
        assertEquals(401, send("POST", "/api/payments/webhooks/iyzico", null, body,
                Map.of("X-Webhook-Signature", "00".repeat(32))).status());
    }

    @Test
    void subscriptionTimeStartsWithThePaymentAndNotWithTheCheckout() {
        long id = checkoutSubscription("WEEKLY");
        assertFalse(subscription(id).getEndDate().isAfter(LocalDateTime.now().plusMinutes(1)), "ödenmeden süre verilmemeli");
        assertEquals("INACTIVE", me().path("subscriptionStatus").asString());

        assertEquals(200, webhook(subscriptionConversation(id), "SUCCEEDED", subscriptionPrice(id)).status());

        assertEquals("ACTIVE", me().path("subscriptionStatus").asString());
        assertDaysFromNow(7, subscription(id).getEndDate());
    }

    @Test
    void repeatedAndParallelSuccessWebhooksGiveOnlyOnePeriod() {
        long id = checkoutSubscription("WEEKLY");
        String conversation = subscriptionConversation(id);
        BigDecimal price = subscriptionPrice(id);

        List<CompletableFuture<Response>> calls = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            calls.add(CompletableFuture.supplyAsync(() -> webhook(conversation, "SUCCEEDED", price)));
        }
        calls.forEach(call -> assertEquals(200, call.join().status()));
        assertEquals(200, webhook(conversation, "SUCCEEDED", price).status());

        assertDaysFromNow(7, subscription(id).getEndDate());
    }

    @Test
    void renewingEarlyKeepsTheRemainingDays() {
        long first = checkoutSubscription("WEEKLY");
        webhook(subscriptionConversation(first), "SUCCEEDED", subscriptionPrice(first));
        long second = checkoutSubscription("WEEKLY");
        webhook(subscriptionConversation(second), "SUCCEEDED", subscriptionPrice(second));
        assertDaysFromNow(14, subscription(second).getEndDate());
    }

    @Test
    void lateFailureDoesNotTakeAwayAPaidSubscription() {
        long id = checkoutSubscription("WEEKLY");
        webhook(subscriptionConversation(id), "SUCCEEDED", subscriptionPrice(id));
        assertEquals(200, webhook(subscriptionConversation(id), "FAILED", null).status());
        assertEquals("ACTIVE", subscription(id).getStatus());
    }

    @Test
    void wrongOrMissingAmountIsRefused() {
        long id = checkoutSubscription("MONTHLY");
        Response tooLittle = webhook(subscriptionConversation(id), "SUCCEEDED", new BigDecimal("1.00"));
        assertEquals(409, tooLittle.status(), tooLittle.raw());
        assertEquals("PAYMENT_AMOUNT_MISMATCH", tooLittle.code());
        assertEquals(409, webhook(subscriptionConversation(id), "SUCCEEDED", null).status());
        assertEquals("INACTIVE", me().path("subscriptionStatus").asString());
    }

    @Test
    void paidReservationIsConfirmedAndCancellingShowsTheRefundAsWaiting() {
        long reservation = reservePaidEvent();
        PaymentTransaction payment = startEventPayment(reservation);
        assertEquals(200, webhook(payment.getConversationId(), "SUCCEEDED", payment.getPaidPrice()).status());
        assertEquals("CONFIRMED", reservationStatus(reservation));

        Response cancelled = send("POST", "/api/reservations/" + reservation + "/cancel", token, null, Map.of());
        assertEquals(200, cancelled.status(), cancelled.raw());
        assertEquals("CANCELLED", cancelled.body().path("status").asString());
        // Testte (ve bugün yayında) gerçek ödeme sağlayıcısı yok: iade "yapıldı" denemez.
        assertEquals(0, cancelled.body().path("refundedAmount").asDouble());
        assertEquals(payment.getPaidPrice().doubleValue(), cancelled.body().path("pendingRefundAmount").asDouble());
        assertEquals(PaymentStatus.SUCCEEDED, payments.findByReservationId(reservation).orElseThrow().getStatus(),
                "para iade edilmedi, kayıt REFUNDED olmamalı");
    }

    @Test
    void paymentThatArrivesAfterTheCancellationDoesNotReopenTheSeat() {
        long reservation = reservePaidEvent();
        PaymentTransaction payment = startEventPayment(reservation);
        assertEquals(200, send("POST", "/api/reservations/" + reservation + "/cancel", token, null, Map.of()).status());

        assertEquals(200, webhook(payment.getConversationId(), "SUCCEEDED", payment.getPaidPrice()).status());

        assertEquals("CANCELLED", reservationStatus(reservation));
        assertEquals(PaymentStatus.SUCCEEDED, payments.findByReservationId(reservation).orElseThrow().getStatus(),
                "paranın geldiği kayıtta kalmalı ki iade edilebilsin");
    }

    // --- yardımcılar

    private Response webhook(String conversationId, String status, BigDecimal paidPrice) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("conversationId", conversationId);
        payload.put("status", status);
        payload.put("providerPaymentId", "it-payment");
        if (paidPrice != null) {
            payload.put("paidPrice", paidPrice);
        }
        String body = JSON.writeValueAsString(payload);
        return send("POST", "/api/payments/webhooks/iyzico", null, body, Map.of("X-Webhook-Signature", sign(body)));
    }

    private static String sign(String body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    private long checkoutSubscription(String interval) {
        for (JsonNode plan : send("GET", "/api/subscriptions/plans", token, null, Map.of()).body()) {
            if (interval.equals(plan.path("intervalType").asString())) {
                Response checkout = send("POST", "/api/subscriptions/checkout/init", token,
                        Map.of("planId", plan.path("id").asLong()), Map.of());
                assertEquals(200, checkout.status(), checkout.raw());
                return checkout.body().path("subscriptionId").asLong();
            }
        }
        throw new AssertionError("plan yok: " + interval);
    }

    private Subscription subscription(long id) {
        return subscriptions.findById(id).orElseThrow();
    }

    private com.startup.social.entity.SubscriptionTransaction subscriptionPayment(long subscriptionId) {
        return subscriptionPayments.findAll().stream()
                .filter(payment -> payment.getSubscription().getId() == subscriptionId)
                .findFirst().orElseThrow();
    }

    private String subscriptionConversation(long subscriptionId) {
        return subscriptionPayment(subscriptionId).getConversationId();
    }

    private BigDecimal subscriptionPrice(long subscriptionId) {
        return subscriptionPayment(subscriptionId).getPaidPrice();
    }

    private long reservePaidEvent() {
        String lastError = "ücretli etkinlik yok";
        for (JsonNode event : send("GET", "/api/events", token, null, Map.of()).body()) {
            JsonNode packages = event.path("packages");
            String query = packages.isArray() && !packages.isEmpty() ? "?packageId=" + packages.get(0).path("id").asLong() : "";
            Response reserved = send("POST", "/api/reservations/events/" + event.path("id").asLong() + query, token, null, Map.of());
            if (reserved.status() == 200 && "AWAITING_PAYMENT".equals(reserved.body().path("status").asString())) {
                if (reserved.body().path("freeCancellation").asBoolean()) {
                    return reserved.body().path("id").asLong();
                }
            }
            lastError = reserved.status() + " " + reserved.raw();
        }
        throw new AssertionError(lastError);
    }

    private PaymentTransaction startEventPayment(long reservationId) {
        Response checkout = send("POST", "/api/payments/checkout/init?reservationId=" + reservationId, token, null, Map.of());
        assertEquals(200, checkout.status(), checkout.raw());
        PaymentTransaction payment = payments.findByReservationId(reservationId).orElseThrow();
        assertNotNull(payment.getPaidPrice());
        return payment;
    }

    private String reservationStatus(long id) {
        return send("GET", "/api/reservations/" + id, token, null, Map.of()).body().path("status").asString();
    }

    private JsonNode me() {
        return send("GET", "/api/me", token, null, Map.of()).body();
    }

    private static void assertDaysFromNow(int days, LocalDateTime actual) {
        Duration difference = Duration.between(LocalDateTime.now().plusDays(days), actual).abs();
        assertTrue(difference.toMinutes() < 5, days + " gün beklenirken bitiş " + actual);
    }
}
