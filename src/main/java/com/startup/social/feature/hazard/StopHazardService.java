package com.startup.social.feature.hazard;

import com.startup.social.audit.Decisions;
import com.startup.social.notice.Notices;
import com.startup.social.config.FeatureFlags;
import com.startup.social.dto.RouteGeometryPointDTO;
import com.startup.social.entity.DriverApplicationStatus;
import com.startup.social.entity.User;
import com.startup.social.exception.BadRequestException;
import com.startup.social.exception.ForbiddenException;
import com.startup.social.exception.NotFoundException;
import com.startup.social.repository.DriverProfileRepository;
import com.startup.social.transport.road.NoStopRange;
import com.startup.social.transport.road.RoutePolylineMatch;
import com.startup.social.transport.road.RoutePolylineMatcher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * "Burada durulamıyor" bildirimleri (özellik: stop-hazards).
 * Etkin yasak nokta = admin onaylı ya da 30 m içinde en az 3 farklı sürücünün açık bildirimi.
 * Rota eşleşmesinde her etkin nokta, rotaya 30 m'den yakınsa ±{@value #BLOCK_HALF_METERS} m'lik NO_STOP aralığı olur.
 */
@Service
public class StopHazardService {

    static final String FEATURE = "stop-hazards";
    static final double CLUSTER_METERS = 30;
    static final int AUTO_CONFIRM_REPORTERS = 3;
    static final double ROUTE_NEAR_METERS = 30;
    static final double BLOCK_HALF_METERS = 40;

    public record HazardView(Long id, double latitude, double longitude, String note, String status,
                             String reporterName, LocalDateTime createdAt, int nearbyReporters) {
    }

    private final StopHazardReportRepository repository;
    private final DriverProfileRepository driverProfileRepository;
    private final FeatureFlags featureFlags;
    private final Decisions decisions;
    private final Notices notices;

    public StopHazardService(StopHazardReportRepository repository,
                             DriverProfileRepository driverProfileRepository,
                             FeatureFlags featureFlags,
                             Decisions decisions,
                             Notices notices) {
        this.repository = repository;
        this.driverProfileRepository = driverProfileRepository;
        this.featureFlags = featureFlags;
        this.decisions = decisions;
        this.notices = notices;
    }

    @Transactional
    public HazardView report(User user, Double latitude, Double longitude, String note) {
        featureFlags.require(FEATURE);
        boolean approvedDriver = driverProfileRepository.findByUserId(user.getId())
                .map(profile -> profile.getStatus() == DriverApplicationStatus.APPROVED).orElse(false);
        if (!approvedDriver) {
            throw new ForbiddenException("Yalnızca onaylı sürücüler bildirebilir");
        }
        if (latitude == null || longitude == null || Math.abs(latitude) > 90 || Math.abs(longitude) > 180) {
            throw new BadRequestException("INVALID_LOCATION", "Konum geçersiz");
        }
        StopHazardReport report = new StopHazardReport();
        report.setReporter(user);
        report.setLatitude(latitude);
        report.setLongitude(longitude);
        report.setNote(note == null || note.isBlank() ? null : note.trim().substring(0, Math.min(300, note.trim().length())));
        report.setCreatedAt(LocalDateTime.now());
        return toView(repository.save(report));
    }

    @Transactional(readOnly = true)
    public List<HazardView> openReports() {
        return repository.findAllByStatusOrderByCreatedAtAsc(StopHazardReport.Status.OPEN).stream().map(this::toView).toList();
    }

    @Transactional
    public HazardView review(Long id, String status) {
        StopHazardReport report = repository.findById(id).orElseThrow(() -> new NotFoundException("Hazard report not found"));
        try {
            report.setStatus(StopHazardReport.Status.valueOf(status));
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new BadRequestException("INVALID_STATUS", "Durum OPEN, CONFIRMED ya da REJECTED olmalı");
        }
        decisions.record(Decisions.Action.STOP_HAZARD, id, status);
        if (report.getStatus() == StopHazardReport.Status.CONFIRMED) {
            notices.send(report.getReporter(), Notices.Kind.HAZARD_CONFIRMED);
        }
        return toView(repository.save(report));
    }

    /** Rota üzerindeki etkin yasak noktalar → NO_STOP aralıkları (rotanın başından metre). */
    @Transactional(readOnly = true)
    public List<NoStopRange> rangesFor(List<RouteGeometryPointDTO> routePath) {
        if (!featureFlags.isEnabled(FEATURE) || routePath == null || routePath.size() < 2) {
            return List.of();
        }
        double minLat = Double.MAX_VALUE, maxLat = -Double.MAX_VALUE, minLng = Double.MAX_VALUE, maxLng = -Double.MAX_VALUE;
        for (RouteGeometryPointDTO point : routePath) {
            minLat = Math.min(minLat, point.getLatitude());
            maxLat = Math.max(maxLat, point.getLatitude());
            minLng = Math.min(minLng, point.getLongitude());
            maxLng = Math.max(maxLng, point.getLongitude());
        }
        double pad = 0.001;
        List<StopHazardReport> nearby = repository.findAllByLatitudeBetweenAndLongitudeBetween(
                minLat - pad, maxLat + pad, minLng - pad, maxLng + pad);
        List<NoStopRange> ranges = new ArrayList<>();
        for (StopHazardReport report : nearby) {
            if (!isActive(report, nearby)) {
                continue;
            }
            RoutePolylineMatch match = RoutePolylineMatcher.findNearestPoint(routePath, report.getLatitude(), report.getLongitude());
            if (match.distanceMeters() <= ROUTE_NEAR_METERS) {
                ranges.add(new NoStopRange(Math.max(0, match.offsetMeters() - BLOCK_HALF_METERS),
                        match.offsetMeters() + BLOCK_HALF_METERS, NoStopRange.Kind.NO_STOP));
            }
        }
        return ranges;
    }

    private boolean isActive(StopHazardReport report, List<StopHazardReport> pool) {
        if (report.getStatus() == StopHazardReport.Status.CONFIRMED) {
            return true;
        }
        if (report.getStatus() == StopHazardReport.Status.REJECTED) {
            return false;
        }
        return reportersNear(report, pool) >= AUTO_CONFIRM_REPORTERS;
    }

    private static int reportersNear(StopHazardReport report, List<StopHazardReport> pool) {
        return (int) pool.stream()
                .filter(other -> other.getStatus() == StopHazardReport.Status.OPEN)
                .filter(other -> RoutePolylineMatcher.distanceMeters(report.getLatitude(), report.getLongitude(),
                        other.getLatitude(), other.getLongitude()) <= CLUSTER_METERS)
                .map(other -> other.getReporter().getId())
                .distinct()
                .count();
    }

    private HazardView toView(StopHazardReport report) {
        List<StopHazardReport> pool = repository.findAllByLatitudeBetweenAndLongitudeBetween(
                report.getLatitude() - 0.001, report.getLatitude() + 0.001, report.getLongitude() - 0.001, report.getLongitude() + 0.001);
        return new HazardView(report.getId(), report.getLatitude(), report.getLongitude(), report.getNote(),
                report.getStatus().name(), report.getReporter().getFullName(), report.getCreatedAt(), reportersNear(report, pool));
    }
}
