package com.startup.social.transport.road;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Rotanın, rotanın başından itibaren metre cinsinden bir parçası ve oraya yolcu alınıp alınamayacağı.
 * Örn: (4200, 30800, NO_STOP) → rotanın 4.2. km'si ile 30.8. km'si arası otoyol.
 */
public record NoStopRange(double startMeters, double endMeters, Kind kind) {

    public enum Kind {
        /** Kesin yasak: otoyol, rampa, kavşak içi, köprü/tünel. ESHOT durağı olsa bile. */
        NO_STOP,
        /** Hızlı yol (Yeşildere, şehirlerarası D-yolu): yalnızca ESHOT durak cebinde durulur. */
        BUS_STOP_ONLY,
        /** Türü belli olmayan yol ya da Altınyol: uygulama burada durmaz, yolcu isterse uyarıyla kendi seçer. */
        DOUBTFUL,
        /** Gece ara sokak (NightRule): uygulama seçmez, yolcu uyarıyla seçebilir. Yalnızca hesap sırasında oluşur, saklanmaz. */
        NIGHT_SIDE_STREET,
        /** Ara sokak: durulabilir ama yakında ESHOT durağı ya da ana cadde varsa o tercih edilir. */
        SIDE_STREET
    }

    // Eski kayıtlarda "kind" alanı yok → NO_STOP okunur (eski kural yalnızca yasakları saklıyordu).
    @JsonCreator
    public NoStopRange(@JsonProperty("startMeters") double startMeters,
                       @JsonProperty("endMeters") double endMeters,
                       @JsonProperty("kind") Kind kind) {
        this.startMeters = startMeters;
        this.endMeters = endMeters;
        this.kind = kind == null ? Kind.NO_STOP : kind;
    }

    public NoStopRange(double startMeters, double endMeters) {
        this(startMeters, endMeters, Kind.NO_STOP);
    }

    public boolean contains(double offsetMeters) {
        return offsetMeters > startMeters && offsetMeters < endMeters;
    }

    /** Araç burada genel olarak duramaz (ESHOT durağı dışında). */
    @JsonIgnore
    public boolean blocksGeneralStops() {
        return kind != Kind.SIDE_STREET;
    }
}
