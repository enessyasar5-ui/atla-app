package com.startup.social.transport.objection;

import com.startup.social.account.Accounts;
import com.startup.social.audit.Decisions;
import com.startup.social.config.FeatureFlags;
import com.startup.social.entity.User;
import com.startup.social.exception.BadRequestException;
import com.startup.social.exception.ConflictException;
import com.startup.social.exception.EnumParam;
import com.startup.social.exception.NotFoundException;
import com.startup.social.notice.Notices;
import com.startup.social.transport.road.OwnStop;
import com.startup.social.transport.road.RoutePolylineMatcher;
import com.startup.social.transport.shared.Inputs;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
class StopObjectionService implements StopObjections {

    private static final int MAX_PER_DAY = 5;
    private static final double OPEN_RADIUS_METERS = 30;
    /** Veritabanında kabaca arama: İzmir'de 30 metreden her yönde büyük. Kesin mesafe sonra ölçülür. */
    private static final double SEARCH_DEGREES = 0.001;

    private final StopObjectionRepository objections;
    private final Accounts accounts;
    private final FeatureFlags features;
    private final Decisions decisions;
    private final Notices notices;

    StopObjectionService(StopObjectionRepository objections, Accounts accounts, FeatureFlags features,
                         Decisions decisions, Notices notices) {
        this.objections = objections;
        this.accounts = accounts;
        this.features = features;
        this.decisions = decisions;
        this.notices = notices;
    }

    @Override
    @Transactional
    public ObjectionView object(User user, Double latitude, Double longitude, String reason, String note) {
        features.require("own-stop");
        Inputs.checkCoordinate(latitude, longitude, "objection");
        OwnStop.Reason why = reason == null || reason.isBlank() ? null : EnumParam.parse(OwnStop.Reason.class, reason, "reason");

        User sender = accounts.lock(user.getId()); // aynı anda gelen itirazlar sınırı aşamasın
        LocalDateTime now = LocalDateTime.now();
        if (objections.countByUser_IdAndCreatedAtAfter(sender.getId(), now.minusDays(1)) >= MAX_PER_DAY) {
            throw new ConflictException("TOO_MANY_OBJECTIONS", "Bugünlük itiraz hakkın doldu");
        }

        StopObjection objection = new StopObjection();
        objection.setUser(sender);
        objection.setLatitude(latitude);
        objection.setLongitude(longitude);
        objection.setReason(why);
        objection.setNote(shortNote(note));
        objection.setCreatedAt(now);
        return view(objections.save(objection));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ObjectionView> open() {
        return objections.findAllByStatusOrderByCreatedAtAscIdAsc(StopObjection.Status.OPEN).stream()
                .map(StopObjectionService::view)
                .toList();
    }

    @Override
    @Transactional
    public ObjectionView review(Long id, String status) {
        StopObjection.Status decision = EnumParam.parse(StopObjection.Status.class, status, "status");
        if (decision == StopObjection.Status.OPEN) {
            throw new BadRequestException("INVALID_STATUS", "Karar APPROVED ya da REJECTED olmalı");
        }
        StopObjection objection = objections.findById(id).orElseThrow(() -> new NotFoundException("Stop objection not found"));
        objection.setStatus(decision); // verilmiş karar sonradan değiştirilebilir: açılan yer yeniden kapanır
        decisions.record(Decisions.Action.STOP_OBJECTION, id, decision.name());
        notices.send(objection.getUser(), decision == StopObjection.Status.APPROVED
                ? Notices.Kind.STOP_OPENED : Notices.Kind.STOP_STAYS_CLOSED);
        return view(objection);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean approvedNear(double latitude, double longitude) {
        return objections.findAllByStatusAndLatitudeBetweenAndLongitudeBetween(StopObjection.Status.APPROVED,
                        latitude - SEARCH_DEGREES, latitude + SEARCH_DEGREES,
                        longitude - SEARCH_DEGREES, longitude + SEARCH_DEGREES).stream()
                .anyMatch(place -> RoutePolylineMatcher.distanceMeters(latitude, longitude,
                        place.getLatitude(), place.getLongitude()) <= OPEN_RADIUS_METERS);
    }

    private static String shortNote(String note) {
        if (note == null || note.isBlank()) {
            return null;
        }
        String text = note.trim();
        return text.length() <= StopObjection.NOTE_LENGTH ? text : text.substring(0, StopObjection.NOTE_LENGTH);
    }

    private static ObjectionView view(StopObjection objection) {
        return new ObjectionView(objection.getId(), objection.getLatitude(), objection.getLongitude(),
                objection.getReason() == null ? null : objection.getReason().name(), objection.getNote(),
                objection.getStatus().name(), objection.getCreatedAt());
    }
}
