package com.startup.social.feature.safety;

import com.startup.social.account.Accounts;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** Özellik: trip-safety. /api/public/** kimliksizdir (SecurityConfig); token tahmin edilemez ve sürelidir. */
@RestController
class SafetyController {

    private final TripSafety safetyService;
    private final Accounts accounts;

    SafetyController(TripSafety safetyService, Accounts accounts) {
        this.safetyService = safetyService;
        this.accounts = accounts;
    }

    @PostMapping("/api/safety/share-links")
    public ResponseEntity<TripSafety.ShareLinkView> createShareLink(@RequestBody Map<String, Long> body) {
        return ResponseEntity.ok(safetyService.createShareLink(accounts.current(), body.get("rideRequestId")));
    }

    @GetMapping("/api/public/trip-share/{token}")
    public ResponseEntity<TripSafety.PublicTripView> publicView(@PathVariable String token) {
        return ResponseEntity.ok(safetyService.publicView(token));
    }

    @PostMapping("/api/safety/emergency")
    public ResponseEntity<TripSafety.EmergencyResult> emergency(@RequestBody Map<String, Object> body) {
        Long rideRequestId = body.get("rideRequestId") instanceof Number number ? number.longValue() : null;
        Double latitude = body.get("latitude") instanceof Number number ? number.doubleValue() : null;
        Double longitude = body.get("longitude") instanceof Number number ? number.doubleValue() : null;
        return ResponseEntity.ok(safetyService.emergency(accounts.current(), rideRequestId, latitude, longitude));
    }

    @GetMapping("/api/safety/emergency-contact")
    public ResponseEntity<TripSafety.EmergencyContact> emergencyContact() {
        return ResponseEntity.ok(safetyService.emergencyContact(accounts.current()));
    }

    @PutMapping("/api/safety/emergency-contact")
    public ResponseEntity<TripSafety.EmergencyContact> updateEmergencyContact(@RequestBody TripSafety.EmergencyContact contact) {
        return ResponseEntity.ok(safetyService.updateEmergencyContact(accounts.current(), contact));
    }
}
