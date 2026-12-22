package com.startup.social.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "driver_profiles")
@Getter
@Setter
@NoArgsConstructor
public class DriverProfile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DriverApplicationStatus status = DriverApplicationStatus.NOT_APPLIED;

    @Column(nullable = false)
    private String licenseNumber;

    @Column(nullable = false)
    private boolean companyOnly;

    @Column(nullable = false)
    private boolean managedByCompany;

    @Column(nullable = false)
    private boolean rewardProgramEnabled;

    @Column(nullable = false)
    private int rewardPointsPerPassenger;

    @Column(nullable = false)
    private int rewardPointBalance;

    @Column(nullable = false)
    private int totalRewardPointsEarned;

    @Column(nullable = false)
    private int totalRewardPointsSpent;

    @Column(name = "point_value_in_try", nullable = false)
    private int pointValueInTry = 1;

    @Column
    private String approvalNotes;

    @Column
    private String homeAddress;

    @Column
    private String homePlaceId;

    @Column
    private Double homeLatitude;

    @Column
    private Double homeLongitude;

    @Column
    private Double homeSnappedLatitude;

    @Column
    private Double homeSnappedLongitude;

    @Column
    private String workAddress;

    @Column
    private String workPlaceId;

    @Column
    private Double workLatitude;

    @Column
    private Double workLongitude;

    @Column
    private Double workSnappedLatitude;

    @Column
    private Double workSnappedLongitude;

    @Column
    private LocalDateTime updatedAt;

    /** Neden inceleme bekliyor (düşük puan, yeniden başvuru). Yalnızca yönetici görür, sürücüye dönen yanıtta yoktur. */
    @Column(length = 200)
    private String reviewReason;

    @OneToOne(mappedBy = "driverProfile", cascade = CascadeType.ALL, orphanRemoval = true)
    private VehicleProfile vehicleProfile;

    @PrePersist
    @PreUpdate
    private void onSave() {
        updatedAt = LocalDateTime.now();
    }
}
