package com.startup.social.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class RideRequestCreateRequestDTO {
    @NotNull(message = "Rota zorunludur")
    private Long routeOfferId;
    private Long originStopId;
    private Long destinationStopId;
    private Double pickupLatitude;
    private Double pickupLongitude;
    private Double destinationLatitude;
    private Double destinationLongitude;
    @Size(max = 120)
    private String pickupName;
    @Size(max = 120)
    private String destinationName;
    @Min(value = 0, message = "Koltuk sayisi negatif olamaz")
    @Max(value = 6, message = "En fazla 6 koltuk istenebilir")
    private int requestedSeats;
    @Min(0)
    @Max(5000)
    private Integer maxPickupWalkMeters;
    @Min(0)
    @Max(5000)
    private Integer maxDestinationWalkMeters;
    /** Yolcu, uygulamanın bulduğu yerde değil tam işaretlediği noktada binmek istiyor (özellik: own-stop). */
    private boolean ownPickup;
    /** Yolun türü belli değilken gösterilen uyarıyı onayladı. */
    private boolean ownPickupConfirmed;
}
