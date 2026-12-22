package com.startup.social.feature.push;

import com.startup.social.account.Accounts;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

/** Özellik: push. Tarayıcı aboneliği kaydı. */
@RestController
@RequestMapping("/api/push")
public class PushController {

    private final PushService pushService;
    private final Accounts accounts;

    public PushController(PushService pushService, Accounts accounts) {
        this.pushService = pushService;
        this.accounts = accounts;
    }

    /** VAPID açık anahtarı; bildirim kapalıysa {"publicKey": null}. */
    @GetMapping("/public-key")
    public ResponseEntity<Map<String, String>> publicKey() {
        Map<String, String> body = new HashMap<>();
        body.put("publicKey", pushService.publicKey());
        return ResponseEntity.ok(body);
    }

    @PostMapping("/subscriptions")
    public ResponseEntity<Void> subscribe(@RequestBody Map<String, Object> body) {
        @SuppressWarnings("unchecked")
        Map<String, String> keys = body.get("keys") instanceof Map<?, ?> map ? (Map<String, String>) map : Map.of();
        pushService.subscribe(accounts.current(), (String) body.get("endpoint"), keys.get("p256dh"), keys.get("auth"));
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/subscriptions")
    public ResponseEntity<Void> unsubscribe(@RequestBody Map<String, String> body) {
        pushService.unsubscribe(accounts.current(), body.get("endpoint"));
        return ResponseEntity.noContent().build();
    }
}
