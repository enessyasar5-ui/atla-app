package com.startup.social.dto;

import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

@Getter
@Setter
public class ReservationResponseDTO {
    private Long id;
    private String status;
    private LocalDateTime createdAt;
    private String userName;
    private String eventTitle;
    private Long eventId;
    private String venueName;
    private boolean paymentRequired;
    /** Ödeme bekleniyorsa son an; geçince yer açılır. */
    private LocalDateTime payUntil;
    private java.math.BigDecimal amountToPay;
    private Long packageId;
    private String packageName;
    private boolean arrivalByCar;
    /** İptal edilince iade edilen tutar (özellik: reservation-cancel). */
    private java.math.BigDecimal refundedAmount;
    /** İptal edildi, iade hakkı var ama iade henüz gönderilemedi: bekleyen tutar. */
    private java.math.BigDecimal pendingRefundAmount;
    /** Şu an iptal edilirse tam iade alır mı (etkinliğe ücretsiz iptal süresinden fazla var mı). */
    private boolean freeCancellation;
}
