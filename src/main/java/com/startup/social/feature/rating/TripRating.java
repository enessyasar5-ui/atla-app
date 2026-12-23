package com.startup.social.feature.rating;

import com.startup.social.entity.RideRequest;
import com.startup.social.entity.User;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Bir yolculuktan sonra bir tarafın diğerine verdiği puan (1–5). Her talep için her taraf bir kez puanlar.
 * Özellik: trip-rating (docs/features/README.md).
 */
@Entity
@Table(name = "trip_ratings", uniqueConstraints = @UniqueConstraint(columnNames = {"ride_request_id", "rater_id"}))
@Getter
@Setter
@NoArgsConstructor
class TripRating {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "ride_request_id")
    private RideRequest rideRequest;

    @ManyToOne(optional = false)
    @JoinColumn(name = "rater_id")
    private User rater;

    @ManyToOne(optional = false)
    @JoinColumn(name = "ratee_id")
    private User ratee;

    @Column(nullable = false)
    private int score;

    /** Virgülle ayrılmış etiketler: ZAMANINDA, GUVENLI_SURUS, TEMIZ_ARAC, KIBAR, GEC_KALDI ... */
    @Column(length = 300)
    private String tags;

    @Column(length = 500)
    private String comment;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
    }
}
