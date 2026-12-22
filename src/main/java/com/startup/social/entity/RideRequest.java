package com.startup.social.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "ride_requests")
@Getter
@Setter
@NoArgsConstructor
public class RideRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "route_offer_id", nullable = false)
    private RouteOffer routeOffer;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "passenger_id", nullable = false)
    private User passenger;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ContextType context;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "origin_stop_id", nullable = false)
    private VirtualStop originStop;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "destination_stop_id", nullable = false)
    private VirtualStop destinationStop;

    @Column(nullable = false)
    private int requestedSeats;

    @Column
    private Double requestedPickupLatitude;

    @Column
    private Double requestedPickupLongitude;

    @Column
    private Double requestedDestinationLatitude;

    @Column
    private Double requestedDestinationLongitude;

    @Column
    private Integer pickupWalkMeters;

    @Column
    private Integer destinationWalkMeters;

    @Column
    private Integer pickupRouteOffsetMeters;

    @Column
    private Integer dropoffRouteOffsetMeters;

    @Column
    private String matchQuality;

    @Column
    private String matchProvider;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private RideRequestStatus status;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "event_id")
    private Event event;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "company_id")
    private Company company;

    @Column(updatable = false)
    private LocalDateTime createdAt;

    /** Yolcu "bindim" onayini verdigi an. Puan yalnizca bu onay varsa verilir. */
    @Column
    private LocalDateTime passengerBoardedAt;

    /** Biniş yerini yolcu seçtiyse ALLOWED ya da DOUBTFUL; uygulama seçtiyse boş (özellik: own-stop). */
    @Column(length = 10)
    private String ownPickup;

    /** Biniş PIN'i (4 hane): talep onaylanınca üretilir, yalnızca yolcu görür, sürücü girer. Özellik: boarding-pin */
    @Column(length = 4)
    private String boardingPin;

    /** Yanlış PIN denemesi; 5'te kilitlenir. */
    @Column
    private Integer boardingPinAttempts;

    /** Sürücü 3 dk bekledi, yolcu gelmedi (özellik: no-show). */
    @Column
    private Boolean noShow;

    /** Sürücünün durakta beklemeye başladığı an (sunucu saati). */
    @Column
    private LocalDateTime driverWaitStartedAt;

    @PrePersist
    private void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }
}
