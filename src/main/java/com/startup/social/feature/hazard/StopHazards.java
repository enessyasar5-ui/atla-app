package com.startup.social.feature.hazard;

import com.startup.social.dto.RouteGeometryPointDTO;
import com.startup.social.entity.User;
import com.startup.social.transport.road.NoStopRange;

import java.time.LocalDateTime;
import java.util.List;

/** Sürücülerin "burada durulmaz" bildirimleri (özellik: stop-hazards). stop_hazard_reports tablosunun sahibi. */
public interface StopHazards {

    record HazardView(Long id, double latitude, double longitude, String note, String status,
                      String reporterName, LocalDateTime createdAt, int nearbyReporters) {
    }

    HazardView report(User driver, Double latitude, Double longitude, String note);

    /** Yolun, etkin bildirimler yüzünden durulamayan parçaları; verilen yolun başından metre. */
    List<NoStopRange> rangesFor(List<RouteGeometryPointDTO> routePath);

    // --- yönetici

    List<HazardView> openReports();

    HazardView review(Long id, String status);
}
