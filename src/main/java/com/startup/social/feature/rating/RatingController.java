package com.startup.social.feature.rating;

import com.startup.social.account.Accounts;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * Puanlama ve şikâyet uçları. Admin uçları /api/admin/** altında (SecurityConfig: ROLE_ADMIN).
 */
@RestController
public class RatingController {

    private final RatingService ratingService;
    private final Accounts accounts;

    public RatingController(RatingService ratingService, Accounts accounts) {
        this.ratingService = ratingService;
        this.accounts = accounts;
    }

    @PostMapping("/api/ratings")
    public ResponseEntity<RatingService.RatingSummary> rate(@RequestBody RatingService.RatingRequest request) {
        return ResponseEntity.ok(ratingService.rate(accounts.current(), request));
    }

    @GetMapping("/api/ratings/pending")
    public ResponseEntity<List<RatingService.PendingRating>> pending() {
        return ResponseEntity.ok(ratingService.pending(accounts.current()));
    }

    @GetMapping("/api/ratings/users/{userId}")
    public ResponseEntity<RatingService.RatingSummary> summary(@PathVariable Long userId) {
        return ResponseEntity.ok(ratingService.summary(userId));
    }

    @PostMapping("/api/reports")
    public ResponseEntity<RatingService.ReportView> report(@RequestBody RatingService.ReportRequest request) {
        return ResponseEntity.ok(ratingService.report(accounts.current(), request));
    }

    @GetMapping("/api/admin/reports")
    public ResponseEntity<List<RatingService.ReportView>> openReports() {
        return ResponseEntity.ok(ratingService.openReports());
    }

    @PatchMapping("/api/admin/reports/{id}")
    public ResponseEntity<RatingService.ReportView> updateReport(@PathVariable Long id, @RequestBody Map<String, String> body) {
        return ResponseEntity.ok(ratingService.updateReport(id, body.get("status"), body.get("adminNote")));
    }
}
