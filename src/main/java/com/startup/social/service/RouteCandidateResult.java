package com.startup.social.service;

import com.startup.social.transport.road.RouteGeometryResult;
import java.util.List;

public record RouteCandidateResult(
        String candidateKey,
        String label,
        RouteGeometryResult geometry,
        int coveredStopCount,
        List<Long> coveredStopIds,
        List<String> coveredStopNames,
        String warning,
        // Google'ın önerdiği rota mı (ilk istekteki ilk rota). Sürücü ekranında varsayılan seçili gelir.
        boolean recommended
) {
}
