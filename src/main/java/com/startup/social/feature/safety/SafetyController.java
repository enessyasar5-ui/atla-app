package com.startup.social.feature.safety;

import com.startup.social.account.Accounts;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** Özellik: trip-safety. /api/public/** kimliksizdir (SecurityConfig); token tahmin edilemez ve sürelidir. */
@RestController
public class SafetyController {

    private final SafetyService safetyService;
    private final Accounts accounts;

    public SafetyController(SafetyService safetyService, Accounts accounts) {
        this.safetyService = safetyService;
        this.accounts = accounts;
    }

    @PostMapping("/api/safety/share-links")
    public ResponseEntity<SafetyService.ShareLinkView> createShareLink(@RequestBody Map<String, Long> body) {
        return ResponseEntity.ok(safetyService.createShareLink(accounts.current(), body.get("rideRequestId")));
    }

    @GetMapping("/api/public/trip-share/{token}")
    public ResponseEntity<SafetyService.PublicTripView> publicView(@PathVariable String token) {
        return ResponseEntity.ok(safetyService.publicView(token));
    }

    @PostMapping("/api/safety/emergency")
    public ResponseEntity<SafetyService.EmergencyResult> emergency(@RequestBody Map<String, Object> body) {
        Long rideRequestId = body.get("rideRequestId") instanceof Number number ? number.longValue() : null;
        Double latitude = body.get("latitude") instanceof Number number ? number.doubleValue() : null;
        Double longitude = body.get("longitude") instanceof Number number ? number.doubleValue() : null;
        return ResponseEntity.ok(safetyService.emergency(accounts.current(), rideRequestId, latitude, longitude));
    }

    @GetMapping("/api/safety/emergency-contact")
    public ResponseEntity<SafetyService.EmergencyContact> emergencyContact() {
        return ResponseEntity.ok(safetyService.emergencyContact(accounts.current()));
    }

    @PutMapping("/api/safety/emergency-contact")
    public ResponseEntity<SafetyService.EmergencyContact> updateEmergencyContact(@RequestBody SafetyService.EmergencyContact contact) {
        return ResponseEntity.ok(safetyService.updateEmergencyContact(accounts.current(), contact));
    }
}
