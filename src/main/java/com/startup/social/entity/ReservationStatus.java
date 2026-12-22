package com.startup.social.entity;

public enum ReservationStatus {
    PENDING,
    APPROVED,
    AWAITING_PAYMENT,
    CONFIRMED,
    REJECTED,
    CANCELLED,
    EXPIRED,
    PAYMENT_FAILED;

    /** Etkinlikte yer tutan durumlar; doluluk bunlardan sayılır. */
    public static final java.util.Set<ReservationStatus> TAKES_A_PLACE =
            java.util.Set.of(PENDING, APPROVED, AWAITING_PAYMENT, CONFIRMED);
}
