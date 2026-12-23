package com.startup.social.feature.rating;

import com.startup.social.entity.RideRequest;
import com.startup.social.entity.User;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** Kullanıcı şikâyeti. Admin inceler. Özellik: trip-rating (şikâyet aynı paket). */
@Entity
@Table(name = "user_reports")
@Getter
@Setter
@NoArgsConstructor
class UserReport {

    public enum Category { UNSAFE_DRIVING, NO_SHOW, RUDE, DIFFERENT_VEHICLE, HARASSMENT, OFF_PLATFORM_PAYMENT, OTHER }

    public enum Status { OPEN, REVIEWING, CLOSED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "reporter_id")
    private User reporter;

    @ManyToOne(optional = false)
    @JoinColumn(name = "reported_id")
    private User reported;

    @ManyToOne
    @JoinColumn(name = "ride_request_id")
    private RideRequest rideRequest;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private Category category;

    @Column(length = 1000)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status = Status.OPEN;

    @Column(length = 1000)
    private String adminNote;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
    }
}
