package com.startup.social.privacy;

import com.startup.social.account.Accounts;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** Özellik: privacy (KVKK). */
@RestController
@RequestMapping("/api/privacy")
class PrivacyController {

    private final Privacy privacy;
    private final Accounts accounts;

    PrivacyController(Privacy privacy, Accounts accounts) {
        this.privacy = privacy;
        this.accounts = accounts;
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> status() {
        return ResponseEntity.ok(privacy.status(accounts.current()));
    }

    /** Mevcut kullanıcı güncel koşulları kabul eder: {"location": true|false} */
    @PostMapping("/accept-terms")
    public ResponseEntity<Map<String, Object>> acceptTerms(@RequestBody Map<String, Boolean> body) {
        return ResponseEntity.ok(privacy.acceptTerms(accounts.current(), Boolean.TRUE.equals(body.get("location"))));
    }

    @PutMapping("/location-consent")
    public ResponseEntity<Map<String, Object>> locationConsent(@RequestBody Map<String, Boolean> body) {
        return ResponseEntity.ok(privacy.updateLocationConsent(accounts.current(), Boolean.TRUE.equals(body.get("consent"))));
    }

    @GetMapping("/export")
    public ResponseEntity<Map<String, Object>> export() {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"atla-verilerim.json\"")
                .body(privacy.export(accounts.current()));
    }

    @PostMapping("/deletion")
    public ResponseEntity<Map<String, Object>> requestDeletion() {
        return ResponseEntity.ok(privacy.requestDeletion(accounts.current()));
    }

    @DeleteMapping("/deletion")
    public ResponseEntity<Map<String, Object>> cancelDeletion() {
        return ResponseEntity.ok(privacy.cancelDeletion(accounts.current()));
    }
}
