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
class RatingController {

    private final Ratings ratingService;
    private final Accounts accounts;

    RatingController(Ratings ratingService, Accounts accounts) {
        this.ratingService = ratingService;
        this.accounts = accounts;
    }

    @PostMapping("/api/ratings")
    public ResponseEntity<Ratings.RatingSummary> rate(@RequestBody Ratings.RatingRequest request) {
        return ResponseEntity.ok(ratingService.rate(accounts.current(), request));
    }

    @GetMapping("/api/ratings/pending")
    public ResponseEntity<List<Ratings.PendingRating>> pending() {
        return ResponseEntity.ok(ratingService.pending(accounts.current()));
    }

    @GetMapping("/api/ratings/users/{userId}")
    public ResponseEntity<Ratings.RatingSummary> summary(@PathVariable Long userId) {
        return ResponseEntity.ok(ratingService.summary(userId));
    }

    @PostMapping("/api/reports")
    public ResponseEntity<Ratings.ReportView> report(@RequestBody Ratings.ReportRequest request) {
        return ResponseEntity.ok(ratingService.report(accounts.current(), request));
    }

    @GetMapping("/api/admin/reports")
    public ResponseEntity<List<Ratings.ReportView>> openReports() {
        return ResponseEntity.ok(ratingService.openReports());
    }

    @PatchMapping("/api/admin/reports/{id}")
    public ResponseEntity<Ratings.ReportView> updateReport(@PathVariable Long id, @RequestBody Map<String, String> body) {
        return ResponseEntity.ok(ratingService.updateReport(id, body.get("status"), body.get("adminNote")));
    }
}
