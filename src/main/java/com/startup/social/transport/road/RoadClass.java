package com.startup.social.transport.road;

/** Bir yol parçasında yolcu alınabilir mi? */
public enum RoadClass {
    /** Kesin yasak: otoyol, rampa, köprü, tünel, geçit. */
    NO_STOP,
    /** Yalnızca ESHOT durak cebinde: hızlı yollar. */
    BUS_STOP_ONLY,
    /** Türü belli olmayan yol ve Altınyol: uygulama yalnızca ESHOT durağını seçer, yolcu isterse kendi noktasını seçer. */
    DOUBTFUL,
    /** Son çare: yakında durak ya da cadde yoksa. */
    SIDE_STREET,
    /** Serbest: şehir içi cadde, bulvar, yan yol. */
    MAIN_STREET
}
