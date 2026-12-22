package com.startup.social.dto;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.List;

@Getter
@Setter
public class RouteMatchResponseDTO {
    private Long routeOfferId;
    private Long activeTripId;
    private Long driverId;
    private String driverName;
    private String context;
    private LocalDateTime activeTripStartedAt;
    private Long routeOriginStopId;
    private String routeOriginStopName;
    private Double routeOriginLatitude;
    private Double routeOriginLongitude;
    private Long routeDestinationStopId;
    private String routeDestinationStopName;
    private Double routeDestinationLatitude;
    private Double routeDestinationLongitude;
    private int availableSeats;
    private int reservedSeats;
    private int remainingSeats;
    private int requestedSeats;
    private boolean requestable;
    private String rejectionReason;
    private String matchQuality;
    private Double requestedPickupLatitude;
    private Double requestedPickupLongitude;
    private Double requestedDestinationLatitude;
    private Double requestedDestinationLongitude;
    private Double pickupLatitude;
    private Double pickupLongitude;
    private Double dropoffLatitude;
    private Double dropoffLongitude;
    private Integer pickupWalkMeters;
    private Integer destinationWalkMeters;
    // Yürüme mesafesi nasıl ölçüldü: GOOGLE_WALKING (gerçek yaya rotası) ya da STRAIGHT_LINE (kuş uçuşu)
    private String walkDistanceSource;
    // Yaya rotası çizgileri (Google encoded polyline): yolcu → biniş noktası, iniş noktası → hedef
    private String pickupWalkPolyline;
    private String dropoffWalkPolyline;
    // Biniş/iniş noktasının türü: BUS_STOP (ESHOT durağı) / MAIN_STREET / SIDE_STREET; durak ise adı
    /** Biniş yerini yolcu seçti: ALLOWED ya da DOUBTFUL (yalnızca talep oluştururken). */
    private String ownPickup;
    /** Bu sürücüyle son günlerde sık gidildi: yolcuya "farklı sürücülerle tanış" denir. */
    private boolean meetOthers;
    private String pickupPointType;
    private String pickupPointName;
    private String dropoffPointType;
    private String dropoffPointName;
    private Integer pickupRouteOffsetMeters;
    private Integer dropoffRouteOffsetMeters;
    private String pickupSnapProvider;
    private String destinationSnapProvider;
    private boolean pickupSnappedToRoad;
    private boolean destinationSnappedToRoad;
    private Integer routeDistanceMeters;
    private Integer routeDurationSeconds;
    private String routingProvider;
    private String routeEncodedPolyline;
    private List<RouteGeometryPointDTO> routePath;
}
