package com.startup.social.transport.road;

/**
 * Google rota adımı: rotanın başından itibaren [startMeters, endMeters] arası, manevra ve talimat metni.
 * Saklanır ki durak kuralları değişince rota yeniden Google'a sorulmadan tekrar sınıflandırılabilsin.
 */
public record RouteStep(double startMeters, double endMeters, String maneuver, String instructions) {

    public double lengthMeters() {
        return Math.max(0, endMeters - startMeters);
    }
}
