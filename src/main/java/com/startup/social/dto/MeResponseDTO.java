package com.startup.social.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class MeResponseDTO {
    private Long id;
    private String fullName;
    private String email;
    private String phone;
    private String role;
    private String activeContext;
    private Long companyId;
    private String companyName;
    private String department;
    private String employeeTitle;
    private String driverStatus;
    private boolean driverRewardProgramEnabled;
    private int driverRewardPointBalance;
    private int driverRewardPointsPerPassenger;
    private String subscriptionStatus;
    /** Geçerli aboneliğin bitişi; abonelik yoksa null. */
    private java.time.LocalDateTime subscriptionEndDate;
    private String homeAddress;
    private String homePlaceId;
    private Double homeLatitude;
    private Double homeLongitude;
    /** Davet/kampanya Atla Puan'ı (özellik: referral). */
    private Integer bonusPoints;
    private Double homeSnappedLatitude;
    private Double homeSnappedLongitude;
    private String workAddress;
    private String workPlaceId;
    private Double workLatitude;
    private Double workLongitude;
    private Double workSnappedLatitude;
    private Double workSnappedLongitude;
}
