package com.startup.social.feature.rating;

import com.startup.social.entity.User;

import java.time.LocalDateTime;
import java.util.List;

/** Yolculuk sonrası puan ve şikâyet (özellik: trip-rating). trip_ratings ve user_reports tablolarının sahibi. */
public interface Ratings {

    record RatingRequest(Long rideRequestId, Integer score, List<String> tags, String comment) {
    }

    record RatingSummary(Long userId, Double average, long count) {
    }

    record PendingRating(Long rideRequestId, Long rateeId, String rateeName, String role, LocalDateTime departureTime) {
    }

    record ReportRequest(Long reportedUserId, Long rideRequestId, String category, String description) {
    }

    record ReportView(Long id, Long reporterId, String reporterName, Long reportedId, String reportedName,
                             Long rideRequestId, String category, String description, String status,
                             String adminNote, LocalDateTime createdAt) {
    }

    RatingSummary rate(User rater, RatingRequest request);

    RatingSummary summary(Long userId);

    /** Kişinin henüz puanlamadığı son yolculukları. */
    List<PendingRating> pending(User user);

    ReportView report(User reporter, ReportRequest request);

    // --- yönetici

    List<ReportView> openReports();

    ReportView updateReport(Long reportId, String status, String adminNote);
}
