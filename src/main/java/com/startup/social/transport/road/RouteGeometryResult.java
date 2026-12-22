package com.startup.social.transport.road;

import com.startup.social.dto.RouteGeometryPointDTO;

import java.util.List;

public record RouteGeometryResult(
        String encodedPolyline,
        List<RouteGeometryPointDTO> routePath,
        Integer distanceMeters,
        Integer durationSeconds,
        String provider,
        // Rotanın durak konamayan parçaları (otoyol/rampa). Bilinmiyorsa boş → her yere durak konabilir.
        List<NoStopRange> noStopRanges,
        // Google adımları (talimat + metre aralığı); kurallar değişince yeniden sınıflandırmak için saklanır.
        List<RouteStep> steps
) {

    public RouteGeometryResult {
        noStopRanges = noStopRanges == null ? List.of() : List.copyOf(noStopRanges);
        steps = steps == null ? List.of() : List.copyOf(steps);
    }

    public RouteGeometryResult(String encodedPolyline,
                               List<RouteGeometryPointDTO> routePath,
                               Integer distanceMeters,
                               Integer durationSeconds,
                               String provider,
                               List<NoStopRange> noStopRanges) {
        this(encodedPolyline, routePath, distanceMeters, durationSeconds, provider, noStopRanges, List.of());
    }

    public RouteGeometryResult(String encodedPolyline,
                               List<RouteGeometryPointDTO> routePath,
                               Integer distanceMeters,
                               Integer durationSeconds,
                               String provider) {
        this(encodedPolyline, routePath, distanceMeters, durationSeconds, provider, List.of(), List.of());
    }
}
