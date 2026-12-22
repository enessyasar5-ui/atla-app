package com.startup.social.dto;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
public class RideRequestResponseDTO {
    private Long id;
    private Long routeOfferId;
    private String routeContext;
    private LocalDateTime routeDepartureTime;
    private String companyName;
    private Long driverId;
    private Long passengerId;
    private String passengerName;
    private String status;
    private String driverName;
    private String driverPlateNumber;
    private String driverVehicleType;
    private String driverVehicleBrandModel;
    private String driverVehicleColor;
    /** Biniş yerini yolcu seçti: ALLOWED ya da DOUBTFUL (özellik: own-stop). Uygulama seçtiyse null. */
    private String ownPickup;
    private Long originStopId;
    private String originStopName;
    private Double originLatitude;
    private Double originLongitude;
    private Long destinationStopId;
    private String destinationStopName;
    private Double destinationLatitude;
    private Double destinationLongitude;
    private Long routeOriginStopId;
    private String routeOriginStopName;
    private Double routeOriginLatitude;
    private Double routeOriginLongitude;
    private Long routeDestinationStopId;
    private String routeDestinationStopName;
    private Double routeDestinationLatitude;
    private Double routeDestinationLongitude;
    private int requestedSeats;
    private Double requestedPickupLatitude;
    private Double requestedPickupLongitude;
    private Double requestedDestinationLatitude;
    private Double requestedDestinationLongitude;
    private Integer pickupWalkMeters;
    private Integer destinationWalkMeters;
    private Integer pickupRouteOffsetMeters;
    private Integer dropoffRouteOffsetMeters;
    private String matchQuality;
    private String matchProvider;
    private LocalDateTime createdAt;
    /** Yolcu biniş onayı verdi mi (sunucu belirler). */
    private boolean passengerBoarded;
    /** Yalnızca yolcuya gönderilir; sürücü bu kodu yolcudan alıp girer. */
    private String boardingPin;
    /** Biniş PIN akışı açık mı (açıksa yolcu kendi başına "bindim" diyemez). */
    private boolean boardingPinRequired;
    /** Bu talebin rotasında şu an aktif yolculuk varsa ID'si (canlı konum kanalı için). */
    private Long activeTripId;
    private int driverRewardPointsAwarded;
    private int driverRewardPointBalance;
}
