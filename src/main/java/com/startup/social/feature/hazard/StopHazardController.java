package com.startup.social.feature.hazard;

import com.startup.social.account.Accounts;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Özellik: stop-hazards. Admin uçları /api/admin/** (ROLE_ADMIN). */
@RestController
class StopHazardController {

    private final StopHazards service;
    private final Accounts accounts;

    StopHazardController(StopHazards service, Accounts accounts) {
        this.service = service;
        this.accounts = accounts;
    }

    @PostMapping("/api/stop-hazards")
    public ResponseEntity<StopHazards.HazardView> report(@RequestBody Map<String, Object> body) {
        Double latitude = body.get("latitude") instanceof Number number ? number.doubleValue() : null;
        Double longitude = body.get("longitude") instanceof Number number ? number.doubleValue() : null;
        return ResponseEntity.ok(service.report(accounts.current(), latitude, longitude, (String) body.get("note")));
    }

    @GetMapping("/api/admin/stop-hazards")
    public ResponseEntity<List<StopHazards.HazardView>> open() {
        return ResponseEntity.ok(service.openReports());
    }

    @PatchMapping("/api/admin/stop-hazards/{id}")
    public ResponseEntity<StopHazards.HazardView> review(@PathVariable Long id, @RequestBody Map<String, String> body) {
        return ResponseEntity.ok(service.review(id, body.get("status")));
    }
}
