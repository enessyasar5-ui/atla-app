package com.startup.social.transport.road;

/** Bir yol parçasında yolcu alınabilir mi? */
public enum RoadClass {
    /** Kesin yasak: otoyol, rampa, köprü, tünel, geçit. */
    NO_STOP,
    /** Yalnızca ESHOT durak cebinde: hızlı yollar ve türü bilinmeyen yollar. */
    BUS_STOP_ONLY,
    /** Son çare: yakında durak ya da cadde yoksa. */
    SIDE_STREET,
    /** Serbest: şehir içi cadde, bulvar, yan yol. */
    MAIN_STREET
}
