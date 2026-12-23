package com.startup.social.feature.safety;

import com.startup.social.entity.RideRequest;
import com.startup.social.entity.User;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Yolculuğu bir yakınla paylaşma linki (/izle/{token}). Tahmin edilemez token, süreli; yolculuk bitince
 * ya da süre dolunca kapanır. Özellik: trip-safety.
 */
@Entity
@Table(name = "trip_share_links", indexes = @Index(columnList = "token", unique = true))
@Getter
@Setter
@NoArgsConstructor
class TripShareLink {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 64, unique = true)
    private String token;

    @ManyToOne(optional = false)
    @JoinColumn(name = "ride_request_id")
    private RideRequest rideRequest;

    @ManyToOne(optional = false)
    @JoinColumn(name = "created_by_id")
    private User createdBy;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    @Column(nullable = false)
    private LocalDateTime expiresAt;

    /** Acil durum butonuyla mı oluşturuldu (izleme sayfasında kırmızı uyarı gösterilir). */
    @Column(nullable = false)
    private boolean emergency;
}
