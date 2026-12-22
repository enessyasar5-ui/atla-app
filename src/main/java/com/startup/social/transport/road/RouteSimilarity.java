package com.startup.social.transport.road;

import com.startup.social.dto.RouteGeometryPointDTO;

import java.util.ArrayList;
import java.util.List;

/**
 * İki rotanın "aslında aynı yol" olup olmadığına karar verir.
 *
 * Neden gerekli? Google'a iki istek atıyoruz (normal + otobansız). Aynı fiziksel yol iki
 * cevapta biraz farklı kodlanmış çizgiyle gelebiliyor; çizgiyi harfiyen karşılaştırınca
 * "farklı" sanılıp listede iki kez görünüyordu.
 *
 * Yöntem: rota A'nın üstüne her SAMPLE_STEP_METERS metrede bir nokta koy, bu noktaların
 * yüzde kaçı rota B'ye NEAR_METERS'tan yakın, ona bak. İki yönde de (A→B ve B→A)
 * oran SAME_ROUTE_RATIO'nun üstündeyse iki rota aynı yol sayılır.
 */
public final class RouteSimilarity {

    static final double SAMPLE_STEP_METERS = 100;
    static final double NEAR_METERS = 80;
    static final double SAME_ROUTE_RATIO = 0.85;

    private RouteSimilarity() {
    }

    public static boolean isSameRoute(List<RouteGeometryPointDTO> first, List<RouteGeometryPointDTO> second) {
        if (first == null || second == null || first.size() < 2 || second.size() < 2) {
            return false;
        }
        return overlapRatio(first, second) >= SAME_ROUTE_RATIO
                && overlapRatio(second, first) >= SAME_ROUTE_RATIO;
    }

    /** `route` üzerindeki örnek noktaların yüzde kaçı `other` rotasına yakın (0..1). */
    static double overlapRatio(List<RouteGeometryPointDTO> route, List<RouteGeometryPointDTO> other) {
        List<RouteGeometryPointDTO> samples = resample(route, SAMPLE_STEP_METERS);
        int near = 0;
        for (RouteGeometryPointDTO sample : samples) {
            int distance = RoutePolylineMatcher.findNearestPoint(other, sample.getLatitude(), sample.getLongitude())
                    .distanceMeters();
            if (distance <= NEAR_METERS) {
                near++;
            }
        }
        return samples.isEmpty() ? 0 : (double) near / samples.size();
    }

    /**
     * Rotayı eşit aralıklı noktalara böler. Google'ın çizgisinde virajlarda çok, düz yolda az
     * nokta olur; eşit aralık olmazsa virajlı kısımlar orana gereğinden fazla ağırlık verir.
     */
    static List<RouteGeometryPointDTO> resample(List<RouteGeometryPointDTO> path, double stepMeters) {
        List<RouteGeometryPointDTO> samples = new ArrayList<>();
        samples.add(path.getFirst());
        double untilNextSample = stepMeters;

        for (int index = 0; index < path.size() - 1; index++) {
            RouteGeometryPointDTO start = path.get(index);
            RouteGeometryPointDTO end = path.get(index + 1);
            double segment = RoutePolylineMatcher.distanceMeters(
                    start.getLatitude(), start.getLongitude(), end.getLatitude(), end.getLongitude());
            double walked = 0;
            while (segment - walked >= untilNextSample) {
                walked += untilNextSample;
                double fraction = walked / segment;
                samples.add(new RouteGeometryPointDTO(
                        start.getLatitude() + (end.getLatitude() - start.getLatitude()) * fraction,
                        start.getLongitude() + (end.getLongitude() - start.getLongitude()) * fraction
                ));
                untilNextSample = stepMeters;
            }
            untilNextSample -= segment - walked;
        }

        samples.add(path.getLast());
        return samples;
    }
}
