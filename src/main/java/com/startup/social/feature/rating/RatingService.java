package com.startup.social.feature.rating;

import com.startup.social.driver.Drivers;
import com.startup.social.audit.Decisions;
import com.startup.social.notice.Notices;
import com.startup.social.config.FeatureFlags;
import com.startup.social.entity.RideRequest;
import com.startup.social.entity.RideRequestStatus;
import com.startup.social.entity.User;
import com.startup.social.exception.BadRequestException;
import com.startup.social.exception.ConflictException;
import com.startup.social.exception.ForbiddenException;
import com.startup.social.exception.NotFoundException;
import com.startup.social.transport.request.RideLookup;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Yolculuk sonrası puanlama ve şikâyet.
 * <ul>
 *   <li>Puanlanabilir: talep COMPLETED ya da yolcu binmiş (passengerBoardedAt dolu), son 7 gün.</li>
 *   <li>Her taraf her talep için bir kez puanlar; sürücü yolcuyu, yolcu sürücüyü.</li>
 *   <li>Otomatik inceleme: en az {@value #REVIEW_MIN_RATINGS} puanı olan sürücünün ortalaması
 *       {@value #REVIEW_THRESHOLD} altına düşerse ya da {@value #REVIEW_OPEN_REPORTS} açık şikâyeti olursa
 *       sürücü profili PENDING_REVIEW olur → eşleşmeden çıkar (RouteOfferService.onlyApprovedDrivers).</li>
 * </ul>
 */
@Service
class RatingService implements Ratings {

    static final String FEATURE = "trip-rating";
    static final int REVIEW_MIN_RATINGS = 5;
    static final double REVIEW_THRESHOLD = 3.5;
    static final int REVIEW_OPEN_REPORTS = 3;
    static final int RATING_WINDOW_DAYS = 7;
    static final Set<String> ALLOWED_TAGS = Set.of(
            "ZAMANINDA", "GUVENLI_SURUS", "TEMIZ_ARAC", "KIBAR", "SOHBET_IYI",
            "GEC_KALDI", "HIZLI_SURUS", "KABA", "ARAC_FARKLI", "GELMEDI");

    private static final Logger LOGGER = LoggerFactory.getLogger(RatingService.class);

    private final TripRatingRepository ratingRepository;
    private final UserReportRepository reportRepository;
    private final RideLookup rides;
    private final Drivers drivers;
    private final FeatureFlags featureFlags;
    private final Decisions decisions;
    private final Notices notices;

    RatingService(TripRatingRepository ratingRepository,
                         UserReportRepository reportRepository,
                         RideLookup rides,
                         Drivers drivers,
                         FeatureFlags featureFlags,
                         Decisions decisions,
                         Notices notices) {
        this.ratingRepository = ratingRepository;
        this.reportRepository = reportRepository;
        this.rides = rides;
        this.drivers = drivers;
        this.featureFlags = featureFlags;
        this.decisions = decisions;
        this.notices = notices;
    }

    @Override
    @Transactional
    public RatingSummary rate(User rater, RatingRequest request) {
        featureFlags.require(FEATURE);
        if (request == null || request.rideRequestId() == null || request.score() == null
                || request.score() < 1 || request.score() > 5) {
            throw new BadRequestException("INVALID_RATING", "Puan 1 ile 5 arasında olmalı");
        }
        RideRequest rideRequest = rides.find(request.rideRequestId());
        User ratee = counterpart(rideRequest, rater);
        if (!isRateable(rideRequest)) {
            throw new ConflictException("NOT_RATEABLE", "Bu yolculuk henüz ya da artık puanlanamaz");
        }
        if (ratingRepository.existsByRideRequest_IdAndRater_Id(rideRequest.getId(), rater.getId())) {
            throw new ConflictException("ALREADY_RATED", "Bu yolculuğu zaten puanladın");
        }
        TripRating rating = new TripRating();
        rating.setRideRequest(rideRequest);
        rating.setRater(rater);
        rating.setRatee(ratee);
        rating.setScore(request.score());
        rating.setTags(cleanTags(request.tags()));
        rating.setComment(trim(request.comment(), 500));
        ratingRepository.save(rating);
        reviewDriverIfNeeded(ratee.getId());
        return summary(ratee.getId());
    }

    @Override
    @Transactional(readOnly = true)
    public RatingSummary summary(Long userId) {
        Double average = ratingRepository.averageScore(userId);
        return new RatingSummary(userId, average == null ? null : Math.round(average * 10) / 10.0, ratingRepository.countByRatee_Id(userId));
    }

    /** Kullanıcının henüz puanlamadığı, puanlanabilir yolculukları (puan kartı için). */
    @Override
    @Transactional(readOnly = true)
    public List<PendingRating> pending(User user) {
        if (!featureFlags.isEnabled(FEATURE)) {
            return List.of();
        }
        return rides.of(user.getId()).stream()
                .filter(this::isRateable)
                .filter(rideRequest -> !ratingRepository.existsByRideRequest_IdAndRater_Id(rideRequest.getId(), user.getId()))
                .limit(5)
                .map(rideRequest -> {
                    boolean iAmPassenger = rideRequest.getPassenger().getId().equals(user.getId());
                    User other = iAmPassenger ? rideRequest.getRouteOffer().getDriver() : rideRequest.getPassenger();
                    return new PendingRating(rideRequest.getId(), other.getId(), other.getFullName(),
                            iAmPassenger ? "DRIVER" : "PASSENGER", rideRequest.getRouteOffer().getDepartureTime());
                })
                .toList();
    }

    @Override
    @Transactional
    public ReportView report(User reporter, ReportRequest request) {
        featureFlags.require(FEATURE);
        if (request == null || request.reportedUserId() == null || request.category() == null) {
            throw new BadRequestException("INVALID_REPORT", "Şikâyet edilen kişi ve kategori gerekli");
        }
        if (request.reportedUserId().equals(reporter.getId())) {
            throw new BadRequestException("INVALID_REPORT", "Kendini şikâyet edemezsin");
        }
        UserReport.Category category;
        try {
            category = UserReport.Category.valueOf(request.category());
        } catch (IllegalArgumentException exception) {
            throw new BadRequestException("INVALID_REPORT", "Bilinmeyen şikâyet kategorisi");
        }
        UserReport report = new UserReport();
        report.setReporter(reporter);
        report.setCategory(category);
        report.setDescription(trim(request.description(), 1000));
        if (request.rideRequestId() != null) {
            RideRequest rideRequest = rides.find(request.rideRequestId());
            User other = counterpart(rideRequest, reporter);
            if (!other.getId().equals(request.reportedUserId())) {
                throw new ForbiddenException("Yalnızca bu yolculuktaki kişiyi şikâyet edebilirsin");
            }
            report.setRideRequest(rideRequest);
            report.setReported(other);
        } else {
            // Yolculuk dışı şikâyet (ör. sohbet): kişi en az bir yolculukta karşı taraf olmuş olmalı
            User other = sharedRideCounterpart(reporter, request.reportedUserId());
            report.setReported(other);
        }
        UserReport saved = reportRepository.save(report);
        LOGGER.info("User report {} opened: category={}, reported={}", saved.getId(), category, saved.getReported().getId());
        reviewDriverIfNeeded(saved.getReported().getId());
        return toView(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ReportView> openReports() {
        return reportRepository.findAllByStatusInOrderByCreatedAtAsc(List.of(UserReport.Status.OPEN, UserReport.Status.REVIEWING))
                .stream().map(this::toView).toList();
    }

    @Override
    @Transactional
    public ReportView updateReport(Long reportId, String status, String adminNote) {
        UserReport report = reportRepository.findById(reportId).orElseThrow(() -> new NotFoundException("Report not found"));
        try {
            report.setStatus(UserReport.Status.valueOf(status));
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new BadRequestException("INVALID_STATUS", "Durum OPEN, REVIEWING ya da CLOSED olmalı");
        }
        report.setAdminNote(trim(adminNote, 1000));
        decisions.record(Decisions.Action.REPORT, reportId, status);
        if (report.getStatus() == UserReport.Status.CLOSED) {
            notices.send(report.getReporter(), Notices.Kind.REPORT_CLOSED); // şikâyet edilene haber verilmez
        }
        return toView(reportRepository.save(report));
    }

    private boolean isRateable(RideRequest rideRequest) {
        boolean happened = rideRequest.getStatus() == RideRequestStatus.COMPLETED || rideRequest.getPassengerBoardedAt() != null;
        LocalDateTime reference = rideRequest.getPassengerBoardedAt() != null
                ? rideRequest.getPassengerBoardedAt()
                : rideRequest.getRouteOffer().getDepartureTime();
        return happened && (reference == null || reference.isAfter(LocalDateTime.now().minusDays(RATING_WINDOW_DAYS)));
    }

    private static User counterpart(RideRequest rideRequest, User user) {
        User driver = rideRequest.getRouteOffer().getDriver();
        User passenger = rideRequest.getPassenger();
        if (driver.getId().equals(user.getId())) {
            return passenger;
        }
        if (passenger.getId().equals(user.getId())) {
            return driver;
        }
        throw new ForbiddenException("Bu yolculukta yer almıyorsun");
    }

    private User sharedRideCounterpart(User reporter, Long otherId) {
        return rides.of(reporter.getId()).stream()
                .map(rideRequest -> counterpart(rideRequest, reporter))
                .filter(user -> user.getId().equals(otherId))
                .findFirst()
                .orElseThrow(() -> new ForbiddenException("Yalnızca yolculuk yaptığın kişileri şikâyet edebilirsin"));
    }

    /** Sürücünün ortalaması düştüyse ya da çok açık şikâyeti varsa incelemeye al (eşleşmeden çıkar). */
    private void reviewDriverIfNeeded(Long userId) {
        if (!drivers.approved(userId)) {
            return;
        }
        Double average = ratingRepository.averageScore(userId);
        long count = ratingRepository.countByRatee_Id(userId);
        long openReports = reportRepository.countByReported_IdAndStatusNot(userId, UserReport.Status.CLOSED);
        boolean lowRating = count >= REVIEW_MIN_RATINGS && average != null && average < REVIEW_THRESHOLD;
        if (lowRating || openReports >= REVIEW_OPEN_REPORTS) {
            drivers.sendToReview(userId, String.format(java.util.Locale.ROOT, "Puan ortalaması %s (%d oy), %d açık şikâyet",
                    average == null ? "-" : String.format(java.util.Locale.ROOT, "%.1f", average), count, openReports));
            LOGGER.warn("Driver {} moved to PENDING_REVIEW (average={}, ratings={}, openReports={})", userId, average, count, openReports);
        }
    }

    private ReportView toView(UserReport report) {
        return new ReportView(report.getId(), report.getReporter().getId(), report.getReporter().getFullName(),
                report.getReported().getId(), report.getReported().getFullName(),
                report.getRideRequest() == null ? null : report.getRideRequest().getId(),
                report.getCategory().name(), report.getDescription(), report.getStatus().name(),
                report.getAdminNote(), report.getCreatedAt());
    }

    private static String cleanTags(List<String> tags) {
        if (tags == null) {
            return null;
        }
        String joined = tags.stream().filter(ALLOWED_TAGS::contains).distinct().collect(Collectors.joining(","));
        return joined.isBlank() ? null : joined;
    }

    private static String trim(String value, int max) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.length() > max ? trimmed.substring(0, max) : trimmed;
    }
}
