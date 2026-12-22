package com.startup.social.transport.objection;

import com.startup.social.audit.Decisions;
import com.startup.social.notice.Notices;
import com.startup.social.config.FeatureFlags;
import com.startup.social.entity.User;
import com.startup.social.exception.BadRequestException;
import com.startup.social.exception.ConflictException;
import com.startup.social.exception.NotFoundException;
import com.startup.social.transport.road.RoutePolylineMatcher;
import com.startup.social.transport.shared.Inputs;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
class StopObjectionService implements StopObjections {

    static final double SAME_PLACE_METERS = 30;
    private static final int MAX_PER_DAY = 5;
    private static final double SEARCH_DEGREES = 0.001; // ~100 m

    private final StopObjectionRepository objections;
    private final FeatureFlags features;
    private final Decisions decisions;
    private final Notices notices;

    StopObjectionService(StopObjectionRepository objections, FeatureFlags features, Decisions decisions, Notices notices) {
        this.objections = objections;
        this.features = features;
        this.decisions = decisions;
        this.notices = notices;
    }

    @Override
    @Transactional
    public ObjectionView object(User user, Double latitude, Double longitude, String reason, String note) {
        features.require("own-stop");
        Inputs.checkCoordinate(latitude, longitude, "stop");
        if (objections.countByUserIdAndCreatedAtAfter(user.getId(), LocalDateTime.now().minusDays(1)) >= MAX_PER_DAY) {
            throw new ConflictException("TOO_MANY_OBJECTIONS", "Bugünlük bildirim hakkın doldu");
        }
        StopObjection objection = new StopObjection();
        objection.setUser(user);
        objection.setLatitude(latitude);
        objection.setLongitude(longitude);
        objection.setReason(shortened(reason, 20));
        objection.setNote(shortened(note, 300));
        objection.setCreatedAt(LocalDateTime.now());
        return view(objections.save(objection));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ObjectionView> open() {
        return objections.findAllByStatusOrderByCreatedAtAsc(StopObjection.Status.OPEN).stream()
                .map(StopObjectionService::view).toList();
    }

    @Override
    @Transactional
    public ObjectionView review(Long id, String status) {
        StopObjection objection = objections.findById(id).orElseThrow(() -> new NotFoundException("Objection not found"));
        try {
            objection.setStatus(StopObjection.Status.valueOf(status));
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new BadRequestException("INVALID_STATUS", "Durum OPEN, APPROVED ya da REJECTED olmalı");
        }
        decisions.record(Decisions.Action.STOP_OBJECTION, id, status);
        switch (objection.getStatus()) {
            case APPROVED -> notices.send(objection.getUser(), Notices.Kind.STOP_OPENED);
            case REJECTED -> notices.send(objection.getUser(), Notices.Kind.STOP_STAYS_CLOSED);
            case OPEN -> { }
        }
        return view(objection);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean approvedNear(double latitude, double longitude) {
        return objections.findAllByStatusAndLatitudeBetweenAndLongitudeBetween(StopObjection.Status.APPROVED,
                        latitude - SEARCH_DEGREES, latitude + SEARCH_DEGREES, longitude - SEARCH_DEGREES, longitude + SEARCH_DEGREES)
                .stream()
                .anyMatch(objection -> RoutePolylineMatcher.distanceMeters(latitude, longitude,
                        objection.getLatitude(), objection.getLongitude()) <= SAME_PLACE_METERS);
    }

    private static String shortened(String text, int max) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String trimmed = text.trim();
        return trimmed.substring(0, Math.min(max, trimmed.length()));
    }

    private static ObjectionView view(StopObjection objection) {
        return new ObjectionView(objection.getId(), objection.getLatitude(), objection.getLongitude(), objection.getReason(),
                objection.getNote(), objection.getStatus().name(), objection.getCreatedAt());
    }
}
