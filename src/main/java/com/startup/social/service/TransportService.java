package com.startup.social.service;

import com.startup.social.transport.road.RoadClassifier;
import com.startup.social.transport.road.NoStopRange;
import com.startup.social.transport.road.RouteStep;
import com.startup.social.transport.road.StopPointSelector;
import com.startup.social.transport.road.BusStopIndex;
import com.startup.social.transport.road.RoutePolylineMatcher;
import com.startup.social.transport.road.RoutePolylineMatch;
import com.startup.social.transport.road.RouteSimilarity;
import com.startup.social.transport.road.RouteGeometryService;
import com.startup.social.transport.road.RouteGeometryResult;
import com.startup.social.transport.road.RoadSnapService;
import com.startup.social.transport.road.RoadSnapResult;
import com.startup.social.transport.road.WalkingDistanceService;
import com.startup.social.exception.BadRequestException;
import com.startup.social.exception.NotFoundException;
import com.startup.social.exception.ForbiddenException;
import com.startup.social.exception.ConflictException;
import com.startup.social.exception.EnumParam;

import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import com.startup.social.dto.PassengerIntentNotificationDTO;
import com.startup.social.dto.RideRequestCreateRequestDTO;
import com.startup.social.dto.RideRequestResponseDTO;
import com.startup.social.dto.RouteCandidateRequestDTO;
import com.startup.social.dto.RouteCandidateResponseDTO;
import com.startup.social.dto.RouteGeometryPointDTO;
import com.startup.social.dto.RouteMatchRequestDTO;
import com.startup.social.dto.RouteMatchResponseDTO;
import com.startup.social.dto.RouteOfferRequestDTO;
import com.startup.social.dto.RouteOfferResponseDTO;
import com.startup.social.dto.RoutePreviewRequestDTO;
import com.startup.social.dto.RoutePreviewResponseDTO;
import com.startup.social.dto.StopSuggestionRequestDTO;
import com.startup.social.dto.TripSessionResponseDTO;
import com.startup.social.dto.VirtualStopResponseDTO;
import com.startup.social.entity.CompanyMembership;
import com.startup.social.entity.ContextType;
import com.startup.social.entity.DriverApplicationStatus;
import com.startup.social.entity.DriverProfile;
import com.startup.social.entity.Event;
import com.startup.social.entity.RideRequest;
import com.startup.social.entity.RideRequestStatus;
import com.startup.social.entity.RouteOffer;
import com.startup.social.entity.StopType;
import com.startup.social.entity.StopSuggestion;
import com.startup.social.entity.Subscription;
import com.startup.social.entity.TripSession;
import com.startup.social.entity.TripSessionStatus;
import com.startup.social.entity.User;
import com.startup.social.entity.VirtualStop;
import com.startup.social.repository.CompanyMembershipRepository;
import com.startup.social.repository.DriverProfileRepository;
import com.startup.social.repository.EventRepository;
import com.startup.social.repository.RideRequestRepository;
import com.startup.social.repository.RouteOfferRepository;
import com.startup.social.repository.StopSuggestionRepository;
import com.startup.social.repository.SubscriptionRepository;
import com.startup.social.repository.TripSessionRepository;
import com.startup.social.repository.VirtualStopRepository;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class TransportService {

    private static final int DEFAULT_STOP_RADIUS_METERS = 150;
    private static final int DEFAULT_REQUESTED_SEATS = 1;
    private static final int DEFAULT_MAX_PICKUP_WALK_METERS = 900;
    private static final int DEFAULT_MAX_DESTINATION_WALK_METERS = 1_200;
    private static final int MIN_PICKUP_DROPOFF_ROUTE_GAP_METERS = 100;
    private static final int ROUTE_CANDIDATE_STOP_COVERAGE_METERS = 450;
    private static final double TEMPORARY_STOP_COORDINATE_TOLERANCE = 0.00001;
    private static final TypeReference<List<RouteGeometryPointDTO>> ROUTE_PATH_TYPE = new TypeReference<>() {
    };
    private static final TypeReference<List<NoStopRange>> NO_STOP_RANGES_TYPE = new TypeReference<>() {
    };
    private static final TypeReference<List<Long>> LONG_LIST_TYPE = new TypeReference<>() {
    };

    private final VirtualStopRepository virtualStopRepository;
    private final StopSuggestionRepository stopSuggestionRepository;
    private final RouteOfferRepository routeOfferRepository;
    private final RideRequestRepository rideRequestRepository;
    private final DriverProfileRepository driverProfileRepository;
    private final CompanyMembershipRepository companyMembershipRepository;
    private final EventRepository eventRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final TripSessionRepository tripSessionRepository;
    private final DriverPointService driverPointService;
    private final RouteGeometryService routeGeometryService;
    private final RoadSnapService roadSnapService;
    private final ObjectMapper objectMapper;
    private final SimpMessagingTemplate messagingTemplate;
    private final PassengerIntentService passengerIntentService;
    private com.startup.social.config.FeatureFlags featureFlags;
    private static final java.security.SecureRandom PIN_RANDOM = new java.security.SecureRandom();
    private static final int MAX_BOARDING_PIN_ATTEMPTS = 5;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setFeatureFlags(com.startup.social.config.FeatureFlags featureFlags) {
        this.featureFlags = featureFlags;
    }

    private com.startup.social.feature.push.PushService pushService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setPushService(com.startup.social.feature.push.PushService pushService) {
        this.pushService = pushService;
    }

    private void push(Long userId, String title, String body, String tag) {
        if (pushService != null) {
            pushService.notifyUser(userId, title, body, "/transport", tag);
        }
    }

    /** "Gelmedi": sürücü durakta en az bu kadar bekledikten sonra işaretleyebilir. */
    private static final long NO_SHOW_MIN_WAIT_SECONDS = 180;

    /**
     * Sürücü yolcuyu durakta bekledi, yolcu gelmedi (özellik: no-show). Talep iptal olur, yolcunun
     * gelmeme sayısı artar. Sürücü beklemeye "Bekle" ile başlar; 3 dk dolmadan işaretlenemez.
     */
    /** Sürücü durağa geldi, beklemeye başladı (sunucu saatini kaydeder; yolcuya bildirim). */
    @Transactional
    public RideRequestResponseDTO startWaiting(User driver, Long rideRequestId) {
        RideRequest rideRequest = lockRideRequest(rideRequestId);
        if (!rideRequest.getRouteOffer().getDriver().getId().equals(driver.getId())) {
            throw new ForbiddenException("Only the route driver can start waiting");
        }
        ensureCurrentStatus(rideRequest, RideRequestStatus.APPROVED, "Only approved ride requests can be waited for");
        if (rideRequest.getDriverWaitStartedAt() == null) {
            rideRequest.setDriverWaitStartedAt(LocalDateTime.now());
            rideRequest = rideRequestRepository.save(rideRequest);
            push(rideRequest.getPassenger().getId(), "Sürücün durakta",
                    "Sürücün biniş noktasında seni bekliyor (3 dk).", "approach-" + rideRequest.getId());
        }
        return toRideRequestResponse(rideRequest, driver);
    }

    @Transactional
    public RideRequestResponseDTO markNoShow(User driver, Long rideRequestId) {
        RideRequest rideRequest = lockRideRequest(rideRequestId);
        if (!rideRequest.getRouteOffer().getDriver().getId().equals(driver.getId())) {
            throw new ForbiddenException("Only the route driver can mark a no-show");
        }
        ensureCurrentStatus(rideRequest, RideRequestStatus.APPROVED, "Only approved ride requests can be marked as no-show");
        if (rideRequest.getPassengerBoardedAt() != null) {
            throw new ConflictException("ALREADY_BOARDED", "Yolcu zaten bindi");
        }
        if (rideRequest.getDriverWaitStartedAt() == null
                || rideRequest.getDriverWaitStartedAt().isAfter(LocalDateTime.now().minusSeconds(NO_SHOW_MIN_WAIT_SECONDS))) {
            throw new ConflictException("WAIT_NOT_OVER", "Yolcuyu en az 3 dakika beklemelisin");
        }
        rideRequest.setStatus(RideRequestStatus.CANCELLED);
        rideRequest.setNoShow(true);
        User passenger = rideRequest.getPassenger();
        passenger.setNoShowCount((passenger.getNoShowCount() == null ? 0 : passenger.getNoShowCount()) + 1);
        RideRequest saved = rideRequestRepository.save(rideRequest);
        refreshRouteGeometryWithApprovedStops(saved.getRouteOffer(), true);
        push(passenger.getId(), "Sürücü seni bulamadı",
                "Sürücü durakta 3 dakika bekledi ve yoluna devam etti. Tekrarlayan gelmemeler hesabını kısıtlayabilir.",
                "noshow-" + saved.getId());
        return toRideRequestResponse(saved, driver);
    }

    private com.startup.social.feature.hazard.StopHazardService stopHazardService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setStopHazardService(com.startup.social.feature.hazard.StopHazardService stopHazardService) {
        this.stopHazardService = stopHazardService;
    }

    private com.startup.social.feature.referral.ReferralService referralService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setReferralService(com.startup.social.feature.referral.ReferralService referralService) {
        this.referralService = referralService;
    }

    private boolean featureOn(String feature) {
        return featureFlags == null || featureFlags.isEnabled(feature);
    }
    // Setter ile: testler ve ESHOT verisi olmayan kurulumlar bunlarsız da çalışır.
    private BusStopIndex busStopIndex;
    private WalkingDistanceService walkingDistanceService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setBusStopIndex(BusStopIndex busStopIndex) {
        this.busStopIndex = busStopIndex;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setWalkingDistanceService(WalkingDistanceService walkingDistanceService) {
        this.walkingDistanceService = walkingDistanceService;
    }

    public TransportService(VirtualStopRepository virtualStopRepository,
                            StopSuggestionRepository stopSuggestionRepository,
                            RouteOfferRepository routeOfferRepository,
                            RideRequestRepository rideRequestRepository,
                            DriverProfileRepository driverProfileRepository,
                            CompanyMembershipRepository companyMembershipRepository,
                            EventRepository eventRepository,
                            SubscriptionRepository subscriptionRepository,
                            TripSessionRepository tripSessionRepository,
                            DriverPointService driverPointService,
                            RouteGeometryService routeGeometryService,
                            RoadSnapService roadSnapService,
                            ObjectMapper objectMapper,
                            SimpMessagingTemplate messagingTemplate,
                            PassengerIntentService passengerIntentService) {
        this.virtualStopRepository = virtualStopRepository;
        this.stopSuggestionRepository = stopSuggestionRepository;
        this.routeOfferRepository = routeOfferRepository;
        this.rideRequestRepository = rideRequestRepository;
        this.driverProfileRepository = driverProfileRepository;
        this.companyMembershipRepository = companyMembershipRepository;
        this.eventRepository = eventRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.tripSessionRepository = tripSessionRepository;
        this.driverPointService = driverPointService;
        this.routeGeometryService = routeGeometryService;
        this.roadSnapService = roadSnapService;
        this.objectMapper = objectMapper;
        this.messagingTemplate = messagingTemplate;
        this.passengerIntentService = passengerIntentService;
    }

    @Transactional(readOnly = true)
    public List<VirtualStopResponseDTO> listStops(ContextType context, User user) {
        Optional<CompanyMembership> membership =
                companyMembershipRepository.findFirstByUserIdAndActiveTrue(user.getId());

        return virtualStopRepository.findAll().stream()
                .filter(VirtualStop::isActive)
                .filter(stop -> {
                    if (context == ContextType.COMPANY) {
                        if (membership.isEmpty()) {
                            return false;
                        }

                        Long companyId = membership.get().getCompany().getId();
                        return (stop.getCompany() != null && stop.getCompany().getId().equals(companyId))
                                || (stop.getEvent() != null
                                && stop.getEvent().getCompany() != null
                                && stop.getEvent().getCompany().getId().equals(companyId));
                    }
                    return stop.getCompany() == null
                            && (stop.getEvent() == null || stop.getEvent().getContext() == ContextType.INDIVIDUAL);
                })
                .map(this::toStopResponse)
                .collect(Collectors.toList());
    }

    @Transactional
    public VirtualStopResponseDTO createStopSuggestion(User user, StopSuggestionRequestDTO request) {
        if (request.getLatitude() == null || request.getLongitude() == null) {
            throw new BadRequestException("Latitude and longitude are required");
        }

        RouteOffer targetRoute = null;
        if (request.getRouteOfferId() != null) {
            RouteOffer routeOffer = routeOfferRepository.findById(request.getRouteOfferId())
                    .orElseThrow(() -> new NotFoundException("Route offer not found with id: " + request.getRouteOfferId()));
            if (routeOffer.getContext() == ContextType.COMPANY) {
                CompanyMembership activeMembership = companyMembershipRepository.findFirstByUserIdAndActiveTrue(user.getId())
                        .orElseThrow(() -> new ForbiddenException("COMPANY_MEMBERSHIP_REQUIRED", "Company rides require an active company membership"));
                if (routeOffer.getCompany() == null
                        || !routeOffer.getCompany().getId().equals(activeMembership.getCompany().getId())) {
                    throw new ForbiddenException("OTHER_COMPANY", "This company ride belongs to a different company");
                }
            }
            targetRoute = routeOffer;
        }

        StopSuggestion suggestion = new StopSuggestion();
        suggestion.setUser(user);
        suggestion.setName(request.getName());
        suggestion.setLatitude(request.getLatitude());
        suggestion.setLongitude(request.getLongitude());
        suggestion.setReason(request.getReason());
        suggestion.setStatus("CREATED");
        suggestion.setCreatedAt(LocalDateTime.now());
        stopSuggestionRepository.save(suggestion);

        VirtualStop virtualStop = new VirtualStop();
        virtualStop.setName(request.getName());
        virtualStop.setLatitude(request.getLatitude());
        virtualStop.setLongitude(request.getLongitude());
        virtualStop.setRadiusMeters(DEFAULT_STOP_RADIUS_METERS);
        virtualStop.setStopType(com.startup.social.entity.StopType.PUBLIC);
        virtualStop.setActive(true);
        virtualStop.setTemporaryStop(true);
        virtualStop.setCreatedBy(user);
        VirtualStop saved = virtualStopRepository.save(virtualStop);

        pushPassengerIntentToNearbyDrivers(user, saved, targetRoute, request.getLatitude(), request.getLongitude());

        return toStopResponse(saved);
    }

    private void pushPassengerIntentToNearbyDrivers(User passenger,
                                                     VirtualStop stop,
                                                     RouteOffer targetRoute,
                                                     double lat,
                                                     double lng) {
        List<TripSession> activeSessions = tripSessionRepository
                .findAllByStatusOrderByStartedAtDesc(TripSessionStatus.STARTED);
        ContextType passengerContext = passenger.getActiveContext() == null
                ? ContextType.INDIVIDUAL
                : passenger.getActiveContext();
        Optional<CompanyMembership> membership =
                companyMembershipRepository.findFirstByUserIdAndActiveTrue(passenger.getId());

        for (TripSession session : activeSessions) {
            RouteOffer route = session.getRouteOffer();
            if (route == null || route.getDriver() == null) continue;

            // If passenger specified a route, only notify that driver
            if (targetRoute != null && !route.getId().equals(targetRoute.getId())) continue;

            // Baglam + sirket kapsami: kurumsal yolcu yalnizca kendi sirketinin sürücüsüne ulasir
            if (route.getContext() != passengerContext
                    || !routeVisibleToPassenger(route, passengerContext, membership)) continue;

            int distanceMeters = nearestDistanceToRoute(lat, lng, route);
            if (distanceMeters > PASSENGER_INTENT_NOTIFY_RADIUS_METERS) continue;

            PassengerIntentNotificationDTO notification = new PassengerIntentNotificationDTO();
            notification.setPassengerId(passenger.getId());
            notification.setPassengerName(passenger.getFullName());
            notification.setVirtualStopId(stop.getId());
            notification.setStopName(stop.getName());
            notification.setStopLatitude(lat);
            notification.setStopLongitude(lng);
            notification.setRouteOfferId(route.getId());
            notification.setRouteOriginName(route.getOriginStop() != null ? route.getOriginStop().getName() : "");
            notification.setRouteDestinationName(route.getDestinationStop() != null ? route.getDestinationStop().getName() : "");
            notification.setDistanceMeters(distanceMeters);

            driverProfileRepository.findByUserId(route.getDriver().getId())
                    .ifPresent(profile -> messagingTemplate.convertAndSend(
                            IntentNotificationScope.driverIntentTopic(profile.getId()),
                            notification
                    ));
        }
    }

    // Haversine: degrees → meters
    private static int haversineMeters(double lat1, double lng1, double lat2, double lng2) {
        final double R = 6_371_000;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return (int) (R * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a)));
    }

    private int nearestDistanceToRoute(double lat, double lng, RouteOffer route) {
        int best = haversineMeters(lat, lng, route.getOriginStop().getLatitude(), route.getOriginStop().getLongitude());
        best = Math.min(best, haversineMeters(lat, lng, route.getDestinationStop().getLatitude(), route.getDestinationStop().getLongitude()));

        if (route.getRoutePathJson() != null) {
            try {
                List<RouteGeometryPointDTO> path = objectMapper.readValue(
                        route.getRoutePathJson(),
                        new tools.jackson.core.type.TypeReference<List<RouteGeometryPointDTO>>() {});
                for (RouteGeometryPointDTO pt : path) {
                    best = Math.min(best, haversineMeters(lat, lng, pt.getLatitude(), pt.getLongitude()));
                }
            } catch (Exception ignored) {}
        }
        return best;
    }

    private static final int PASSENGER_INTENT_NOTIFY_RADIUS_METERS = 2_000;

    /** Etkinliğe giden bir sürüş (özellik: event-rides). Sürücünün yalnızca ilk adı gösterilir. */
    public record EventRideView(Long routeOfferId, String driverFirstName, LocalDateTime departureTime,
                                int remainingSeats, String originName, boolean active,
                                Double destinationLatitude, Double destinationLongitude) {
    }

    /** Bu etkinliğe giden, yaklaşan ya da şu an aktif sürüşler (yalnızca onaylı sürücüler, kullanıcının görebildikleri). */
    @Transactional(readOnly = true)
    public List<EventRideView> listEventRides(User user, Long eventId) {
        if (!featureOn("event-rides")) {
            return List.of();
        }
        Optional<CompanyMembership> membership = companyMembershipRepository.findFirstByUserIdAndActiveTrue(user.getId());
        LocalDateTime from = LocalDateTime.now().minusHours(3);
        List<RouteOffer> routes = onlyApprovedDrivers(routeOfferRepository.findAllByOrderByDepartureTimeAsc().stream()
                .filter(route -> route.getEvent() != null && route.getEvent().getId().equals(eventId))
                .filter(route -> !route.getDriver().getId().equals(user.getId()))
                .filter(route -> route.getDepartureTime() == null || route.getDepartureTime().isAfter(from))
                .filter(route -> routeVisibleToPassenger(route, route.getContext(), membership))
                .collect(Collectors.toList()));
        return routes.stream().map(route -> {
            boolean active = tripSessionRepository
                    .findFirstByRouteOffer_IdAndStatusOrderByStartedAtDesc(route.getId(), TripSessionStatus.STARTED).isPresent();
            int remaining = Math.max(0, route.getAvailableSeats() - reservedSeatCount(route));
            String fullName = route.getDriver().getFullName();
            return new EventRideView(route.getId(), fullName == null ? null : fullName.trim().split("\\s+")[0],
                    route.getDepartureTime(), remaining,
                    route.getOriginStop() == null ? null : route.getOriginStop().getName(), active,
                    route.getDestinationStop() == null ? null : route.getDestinationStop().getLatitude(),
                    route.getDestinationStop() == null ? null : route.getDestinationStop().getLongitude());
        }).filter(view -> view.remainingSeats() > 0).toList();
    }

    @Transactional
    public List<RouteOfferResponseDTO> listRouteOffers(ContextType context,
                                                       User user,
                                                       boolean activeOnly) {
        Optional<CompanyMembership> membership =
                companyMembershipRepository.findFirstByUserIdAndActiveTrue(user.getId());

        List<RouteOffer> scopedRoutes = routeOfferRepository.findAllByOrderByDepartureTimeAsc().stream()
                .filter(route -> route.getContext() == context)
                .filter(route -> {
                    if (context == ContextType.COMPANY) {
                        return membership.isPresent()
                                && route.getCompany() != null
                                && route.getCompany().getId().equals(membership.get().getCompany().getId());
                    }
                    return !route.isCompanyOnly();
                })
                .collect(Collectors.toList());
        scopedRoutes = onlyApprovedDrivers(scopedRoutes);

        List<Long> routeIds = scopedRoutes.stream().map(RouteOffer::getId).collect(Collectors.toList());
        var activeTripsByRouteId = routeIds.isEmpty() ? java.util.Map.<Long, TripSession>of() : tripSessionRepository
                .findAllByRouteOffer_IdInAndStatus(routeIds, TripSessionStatus.STARTED)
                .stream()
                .collect(Collectors.toMap(
                        tripSession -> tripSession.getRouteOffer().getId(),
                        tripSession -> tripSession,
                        (left, right) -> left.getStartedAt().isAfter(right.getStartedAt()) ? left : right
                ));

        return scopedRoutes.stream()
                .map(route -> new RouteMatchCandidate(route, activeTripsByRouteId.get(route.getId())))
                .filter(candidate -> !activeOnly || candidate.activeTrip() != null)
                .sorted(Comparator
                        .comparing(RouteMatchCandidate::activeTrip, Comparator.nullsLast(Comparator.comparing(TripSession::getStartedAt).reversed()))
                        .thenComparing(candidate -> candidate.route().getDepartureTime()))
                .peek(candidate -> ensureRouteGeometry(candidate.route()))
                .map(candidate -> toRouteResponse(candidate.route(), candidate.activeTrip()))
                .collect(Collectors.toList());
    }

    @Transactional
    public List<RouteMatchResponseDTO> listRouteMatches(User user, RouteMatchRequestDTO request) {
        validateCoordinate(request.getPickupLatitude(), request.getPickupLongitude(), "pickup");
        validateCoordinate(request.getDestinationLatitude(), request.getDestinationLongitude(), "destination");

        ContextType context = resolveContext(request.getContext());
        Optional<CompanyMembership> membership =
                companyMembershipRepository.findFirstByUserIdAndActiveTrue(user.getId());
        int requestedSeats = normalizeRequestedSeats(request.getRequestedSeats());
        int maxPickupWalkMeters = normalizeMaxWalkMeters(
                request.getMaxPickupWalkMeters(),
                DEFAULT_MAX_PICKUP_WALK_METERS
        );
        int maxDestinationWalkMeters = normalizeMaxWalkMeters(
                request.getMaxDestinationWalkMeters(),
                DEFAULT_MAX_DESTINATION_WALK_METERS
        );
        RoadSnapResult pickupSnap = roadSnapService.snapToNearestRoad(
                request.getPickupLatitude(),
                request.getPickupLongitude()
        );
        RoadSnapResult destinationSnap = roadSnapService.snapToNearestRoad(
                request.getDestinationLatitude(),
                request.getDestinationLongitude()
        );

        List<TripSession> activeSessions = tripSessionRepository.findAllByStatusOrderByStartedAtDesc(TripSessionStatus.STARTED);
        java.util.Set<Long> approvedDriverIds = approvedDriverUserIds(activeSessions.stream()
                .map(tripSession -> tripSession.getRouteOffer().getDriver().getId())
                .collect(Collectors.toSet()));

        return activeSessions
                .stream()
                .filter(tripSession -> approvedDriverIds.contains(tripSession.getRouteOffer().getDriver().getId()))
                .filter(tripSession -> tripSession.getRouteOffer().getContext() == context)
                .filter(tripSession -> !tripSession.getRouteOffer().getDriver().getId().equals(user.getId()))
                .filter(tripSession -> routeVisibleToPassenger(tripSession.getRouteOffer(), context, membership))
                .map(tripSession -> buildRouteMatchResponse(
                        tripSession.getRouteOffer(),
                        tripSession,
                        request,
                        pickupSnap,
                        destinationSnap,
                        requestedSeats,
                        maxPickupWalkMeters,
                        maxDestinationWalkMeters
                ))
                .filter(Objects::nonNull)
                .sorted(Comparator
                        .comparing((RouteMatchResponseDTO candidate) -> !candidate.isRequestable())
                        .thenComparingInt(candidate -> nullableMeters(candidate.getPickupWalkMeters())
                                + nullableMeters(candidate.getDestinationWalkMeters()))
                        .thenComparing(RouteMatchResponseDTO::getActiveTripStartedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .collect(Collectors.toList());
    }

    @Transactional
    public List<RouteOfferResponseDTO> listMyRouteOffers(User user) {
        requireApprovedDriver(user);

        List<RouteOffer> driverRoutes = routeOfferRepository.findAllByOrderByDepartureTimeAsc().stream()
                .filter(route -> route.getDriver().getId().equals(user.getId()))
                .collect(Collectors.toList());

        List<Long> routeIds = driverRoutes.stream().map(RouteOffer::getId).collect(Collectors.toList());
        var activeTripsByRouteId = routeIds.isEmpty() ? java.util.Map.<Long, TripSession>of() : tripSessionRepository
                .findAllByRouteOffer_IdInAndStatus(routeIds, TripSessionStatus.STARTED)
                .stream()
                .collect(Collectors.toMap(
                        tripSession -> tripSession.getRouteOffer().getId(),
                        tripSession -> tripSession,
                        (left, right) -> left.getStartedAt().isAfter(right.getStartedAt()) ? left : right
                ));

        return driverRoutes.stream()
                .sorted(Comparator
                        .comparing((RouteOffer route) -> activeTripsByRouteId.get(route.getId()), Comparator.nullsLast(Comparator.comparing(TripSession::getStartedAt).reversed()))
                        .thenComparing(RouteOffer::getDepartureTime))
                .peek(this::ensureRouteGeometry)
                .map(route -> toRouteResponse(route, activeTripsByRouteId.get(route.getId())))
                .collect(Collectors.toList());
    }

    @Transactional
    public TripSessionResponseDTO startTrip(User user, Long routeOfferId) {
        requireApprovedDriver(user);

        RouteOffer routeOffer = routeOfferRepository.findByIdForUpdate(routeOfferId)
                .orElseThrow(() -> new NotFoundException("Route offer not found with id: " + routeOfferId));

        if (!routeOffer.getDriver().getId().equals(user.getId())) {
            throw new ForbiddenException("Only the route driver can start this trip");
        }
        ensureRouteGeometry(routeOffer);

        Optional<TripSession> existingRouteTrip = tripSessionRepository
                .findFirstByRouteOffer_IdAndStatusOrderByStartedAtDesc(routeOfferId, TripSessionStatus.STARTED);
        if (existingRouteTrip.isPresent()) {
            if (!existingRouteTrip.get().getDriver().getId().equals(user.getId())) {
                throw new ConflictException("This route is already started by another driver session");
            }
            return toTripSessionResponse(existingRouteTrip.get());
        }

        tripSessionRepository.findFirstByDriver_IdAndStatusOrderByStartedAtDesc(user.getId(), TripSessionStatus.STARTED)
                .ifPresent(activeTrip -> {
                    throw new ConflictException("TRIP_ALREADY_ACTIVE", "Driver already has an active trip");
                });

        TripSession tripSession = new TripSession();
        tripSession.setRouteOffer(routeOffer);
        tripSession.setDriver(user);
        tripSession.setStatus(TripSessionStatus.STARTED);
        tripSession.setStartedAt(LocalDateTime.now());
        TripSession saved = tripSessionRepository.save(tripSession);

        // Havuzdaki yolcu niyetlerini bu rota ile eşleştir ve snap uygula
        passengerIntentService.matchIntentsOnTripStart(saved);

        return toTripSessionResponse(saved);
    }

    @Transactional
    public RouteOfferResponseDTO updateRouteSeats(User user, Long routeOfferId, int availableSeats) {
        requireApprovedDriver(user);

        if (availableSeats < 1 || availableSeats > 6) {
            throw new BadRequestException("Available seats must be between 1 and 6");
        }

        RouteOffer routeOffer = routeOfferRepository.findByIdForUpdate(routeOfferId)
                .orElseThrow(() -> new NotFoundException("Route offer not found with id: " + routeOfferId));

        if (!routeOffer.getDriver().getId().equals(user.getId())) {
            throw new ForbiddenException("Only the route driver can update available seats");
        }

        int reservedSeats = rideRequestRepository.findAllByRouteOfferId(routeOffer.getId()).stream()
                .filter(existing -> EnumSet.of(RideRequestStatus.PENDING, RideRequestStatus.APPROVED).contains(existing.getStatus()))
                .mapToInt(RideRequest::getRequestedSeats)
                .sum();

        if (availableSeats < reservedSeats) {
            throw new ConflictException("Available seats cannot be lower than pending and approved requests");
        }

        routeOffer.setAvailableSeats(availableSeats);
        RouteOffer savedRoute = routeOfferRepository.save(routeOffer);
        TripSession activeTrip = tripSessionRepository
                .findFirstByRouteOffer_IdAndStatusOrderByStartedAtDesc(savedRoute.getId(), TripSessionStatus.STARTED)
                .orElse(null);
        return toRouteResponse(savedRoute, activeTrip);
    }

    @Transactional
    public TripSessionResponseDTO endTrip(User user, Long routeOfferId) {
        RouteOffer routeOffer = routeOfferRepository.findByIdForUpdate(routeOfferId)
                .orElseThrow(() -> new NotFoundException("Route offer not found with id: " + routeOfferId));

        if (!routeOffer.getDriver().getId().equals(user.getId())) {
            throw new ForbiddenException("Only the route driver can end this trip");
        }

        TripSession activeTrip = tripSessionRepository
                .findFirstByRouteOffer_IdAndStatusOrderByStartedAtDesc(routeOfferId, TripSessionStatus.STARTED)
                .orElseThrow(() -> new ConflictException("NO_ACTIVE_TRIP", "No active trip exists for this route"));

        if (!activeTrip.getDriver().getId().equals(user.getId())) {
            throw new ForbiddenException("Only the route driver can end this trip");
        }

        activeTrip.setStatus(TripSessionStatus.ENDED);
        activeTrip.setEndedAt(LocalDateTime.now());
        TripSession savedTrip = tripSessionRepository.save(activeTrip);

        // Sürüş bitince bu rotanın AÇIK taleplerini kapat — yoksa sonraki sürüşe taşınır:
        // eski APPROVED talepler kalırsa duraklar bozulur, koltuk dolu görünür, yeni
        // sürüş/talep "kapalı" olur. APPROVED → COMPLETED (puan), PENDING → CANCELLED.
        List<RideRequest> openRequests = rideRequestRepository.findAllByRouteOfferId(routeOffer.getId()).stream()
                .filter(r -> EnumSet.of(RideRequestStatus.PENDING, RideRequestStatus.APPROVED).contains(r.getStatus()))
                .toList();
        for (RideRequest r : openRequests) {
            if (r.getStatus() == RideRequestStatus.APPROVED) {
                r.setStatus(RideRequestStatus.COMPLETED);
                driverPointService.awardPointsForCompletedRide(r);
            } else {
                r.setStatus(RideRequestStatus.CANCELLED);
            }
        }
        if (!openRequests.isEmpty()) {
            rideRequestRepository.saveAll(openRequests);
        }

        return toTripSessionResponse(savedTrip);
    }

    @Transactional(readOnly = true)
    public RoutePreviewResponseDTO previewRoute(User user, RoutePreviewRequestDTO request) {
        requireApprovedDriver(user);

        ContextType context = resolveContext(request.getContext());
        Optional<CompanyMembership> membership =
                companyMembershipRepository.findFirstByUserIdAndActiveTrue(user.getId());
        VirtualStop originStop = findStop(request.getOriginStopId(), "origin");
        VirtualStop destinationStop = findStop(request.getDestinationStopId(), "destination");

        validateStopPair(originStop, destinationStop);
        validateStopAccess(context, membership, originStop, "origin");
        validateStopAccess(context, membership, destinationStop, "destination");

        RouteGeometryResult routeGeometry = routeGeometryService.computeRoute(originStop, destinationStop, List.of());
        return toRoutePreviewResponse(context, originStop, destinationStop, routeGeometry);
    }

    @Transactional(readOnly = true)
    public List<RouteCandidateResponseDTO> listRouteCandidates(User user, RouteCandidateRequestDTO request) {
        requireApprovedDriver(user);

        ContextType context = resolveContext(request.getContext());
        Optional<CompanyMembership> membership =
                companyMembershipRepository.findFirstByUserIdAndActiveTrue(user.getId());

        VirtualStop originStop = resolveTransientRouteStop(
                user,
                context,
                membership,
                request.getOriginStopId(),
                request.getOriginLatitude(),
                request.getOriginLongitude(),
                request.getOriginName(),
                "Driver origin",
                "origin"
        );
        VirtualStop destinationStop = resolveTransientRouteStop(
                user,
                context,
                membership,
                request.getDestinationStopId(),
                request.getDestinationLatitude(),
                request.getDestinationLongitude(),
                request.getDestinationName(),
                "Driver destination",
                "destination"
        );

        validateStopPair(originStop, destinationStop);
        validateStopAccess(context, membership, originStop, "origin");
        validateStopAccess(context, membership, destinationStop, "destination");

        return buildRouteCandidates(context, membership, originStop, destinationStop)
                .stream()
                .map(candidate -> {
                    RouteCandidateResponseDTO dto = toRouteCandidateResponse(candidate);
                    List<RouteGeometryPointDTO> path = (candidate.geometry() != null && candidate.geometry().routePath() != null)
                            ? candidate.geometry().routePath() : List.of();
                    dto.setNearbyIntentCount(passengerIntentService.countNearbyIntents(
                            context,
                            path,
                            originStop.getLatitude(), originStop.getLongitude(),
                            destinationStop.getLatitude(), destinationStop.getLongitude()));
                    return dto;
                })
                .toList();
    }

    @Transactional
    public RouteOfferResponseDTO createRouteOffer(User user, RouteOfferRequestDTO request) {
        requireApprovedDriver(user);

        ContextType context = resolveContext(request.getContext());
        Optional<CompanyMembership> membership =
                companyMembershipRepository.findFirstByUserIdAndActiveTrue(user.getId());

        VirtualStop originStop = resolveRouteStop(
                user,
                context,
                membership,
                request.getOriginStopId(),
                request.getOriginLatitude(),
                request.getOriginLongitude(),
                request.getOriginName(),
                "Driver origin",
                "origin"
        );
        VirtualStop destinationStop = resolveRouteStop(
                user,
                context,
                membership,
                request.getDestinationStopId(),
                request.getDestinationLatitude(),
                request.getDestinationLongitude(),
                request.getDestinationName(),
                "Driver destination",
                "destination"
        );

        validateStopPair(originStop, destinationStop);
        validateStopAccess(context, membership, originStop, "origin");
        validateStopAccess(context, membership, destinationStop, "destination");

        RouteOffer routeOffer = routeOfferRepository
                .findFirstByDriver_IdAndContextAndOriginStop_IdAndDestinationStop_IdOrderByDepartureTimeDesc(
                        user.getId(),
                        context,
                        originStop.getId(),
                        destinationStop.getId()
                )
                // Etkinlige bagli rota ile normal rota (ayni duraklar) birbirinin uzerine yazilmasin.
                .filter(existing -> java.util.Objects.equals(
                        existing.getEvent() == null ? null : existing.getEvent().getId(), request.getEventId()))
                .orElseGet(RouteOffer::new);

        routeOffer.setDriver(user);
        routeOffer.setContext(context);
        routeOffer.setDepartureTime(request.getDepartureTime() == null ? LocalDateTime.now() : request.getDepartureTime());
        routeOffer.setOriginStop(originStop);
        routeOffer.setDestinationStop(destinationStop);
        routeOffer.setAvailableSeats(normalizeAvailableSeats(request.getAvailableSeats()));
        routeOffer.setCompanyOnly(context == ContextType.COMPANY || request.isCompanyOnly());
        routeOffer.setNotes(request.getNotes());
        routeOffer.setCompany(null);
        routeOffer.setEvent(null);

        if (request.getSelectedCandidateKey() != null && !request.getSelectedCandidateKey().isBlank()) {
            RouteCandidateResult selectedCandidate = buildRouteCandidates(context, membership, originStop, destinationStop)
                    .stream()
                    .filter(candidate -> candidate.candidateKey().equals(request.getSelectedCandidateKey()))
                    .findFirst()
                    .orElseThrow(() -> new ConflictException("CANDIDATE_EXPIRED", "Secilen rota adayi artik gecerli degil"));
            applyRouteCandidate(routeOffer, selectedCandidate);
        } else {
            applyRouteGeometry(routeOffer, routeGeometryService.computeRoute(originStop, destinationStop, List.of()));
            routeOffer.setCoveredStopCount(0);
            routeOffer.setCoveredStopIdsJson(writeLongList(List.of()));
            routeOffer.setRouteCandidateSource(routeOffer.getRoutingProvider());
            routeOffer.setRouteCandidateWarning(null);
        }

        if (context == ContextType.COMPANY) {
            CompanyMembership companyMembership = membership
                    .orElseThrow(() -> new ForbiddenException("COMPANY_MEMBERSHIP_REQUIRED", "Company routes require an active company membership"));
            routeOffer.setCompany(companyMembership.getCompany());
        }

        if (request.getEventId() != null) {
            Event event = eventRepository.findById(request.getEventId())
                    .orElseThrow(() -> new NotFoundException("Event not found with id: " + request.getEventId()));
            routeOffer.setEvent(event);
        }

        RouteOffer savedRouteOffer = routeOfferRepository.save(routeOffer);
        savedRouteOffer = refreshRouteGeometryWithApprovedStops(savedRouteOffer, false);
        return toRouteResponse(savedRouteOffer);
    }

    @Transactional
    public RideRequestResponseDTO createRideRequest(User user, RideRequestCreateRequestDTO request) {
        // Kilitli okuma: koltuk sayimi ile talep kaydi arasinda baska talep araya giremez.
        RouteOffer routeOffer = routeOfferRepository.findByIdForUpdate(request.getRouteOfferId())
                .orElseThrow(() -> new NotFoundException("Route offer not found with id: " + request.getRouteOfferId()));
        int requestedSeats = normalizeRequestedSeats(request.getRequestedSeats());

        if (routeOffer.getDriver().getId().equals(user.getId())) {
            throw new ConflictException("Driver cannot create a ride request for their own route");
        }

        // Askiya alinmis / reddedilmis sürücü yolcu alamaz.
        if (approvedDriverUserIds(java.util.Set.of(routeOffer.getDriver().getId())).isEmpty()) {
            throw new ConflictException("This driver is not currently accepting passengers");
        }

        TripSession activeTrip = tripSessionRepository.findFirstByRouteOffer_IdAndStatusOrderByStartedAtDesc(routeOffer.getId(), TripSessionStatus.STARTED)
                .orElseThrow(() -> new ConflictException("TRIP_NOT_STARTED", "Ride requests can only be created for active trips"));

        Optional<CompanyMembership> membership = Optional.empty();
        if (routeOffer.getContext() == ContextType.COMPANY) {
            CompanyMembership activeMembership = companyMembershipRepository.findFirstByUserIdAndActiveTrue(user.getId())
                    .orElseThrow(() -> new ForbiddenException("COMPANY_MEMBERSHIP_REQUIRED", "Company rides require an active company membership"));

            if (routeOffer.getCompany() == null
                    || !routeOffer.getCompany().getId().equals(activeMembership.getCompany().getId())) {
                throw new ForbiddenException("OTHER_COMPANY", "This company ride belongs to a different company");
            }
            membership = Optional.of(activeMembership);
        }

        ensureSubscriptionIfRequired(user, routeOffer.getContext());

        boolean hasActiveRequest = rideRequestRepository.findAllByRouteOfferId(routeOffer.getId()).stream()
                .anyMatch(existing -> existing.getPassenger().getId().equals(user.getId())
                        && EnumSet.of(RideRequestStatus.PENDING, RideRequestStatus.APPROVED).contains(existing.getStatus()));
        if (hasActiveRequest) {
            throw new ConflictException("ALREADY_REQUESTED", "You already have an active ride request for this route");
        }

        int reservedSeats = reservedSeatCount(routeOffer);

        if (reservedSeats + requestedSeats > routeOffer.getAvailableSeats()) {
            throw new ConflictException("NOT_ENOUGH_SEATS", "Not enough seats left on this route");
        }

        RouteMatchResponseDTO routeMatch = null;
        VirtualStop selectedOriginStop;
        VirtualStop selectedDestinationStop;

        if (hasCoordinateRideRequest(request)) {
            requireCompleteCoordinateRideRequest(request);
            routeMatch = computeRouteMatchForRequest(routeOffer, activeTrip, request, requestedSeats);
            if (!routeMatch.isRequestable()) {
                throw new ConflictException("Ride request is not available for this route: " + routeMatch.getRejectionReason());
            }
            selectedOriginStop = createMatchedVirtualStop(
                    user,
                    routeOffer,
                    safeStopName(request.getPickupName(), "Sanal durak"),
                    routeMatch.getPickupLatitude(),
                    routeMatch.getPickupLongitude()
            );
            selectedDestinationStop = createMatchedVirtualStop(
                    user,
                    routeOffer,
                    safeStopName(request.getDestinationName(), "Hedefe en yakin inis"),
                    routeMatch.getDropoffLatitude(),
                    routeMatch.getDropoffLongitude()
            );
        } else {
            selectedOriginStop = resolveRideRequestStop(
                    request.getOriginStopId(),
                    routeOffer.getOriginStop(),
                    "origin"
            );
            selectedDestinationStop = resolveRideRequestStop(
                    request.getDestinationStopId(),
                    routeOffer.getDestinationStop(),
                    "destination"
            );
        }
        validateRideRequestStops(routeOffer, membership, selectedOriginStop, selectedDestinationStop);

        RideRequest rideRequest = new RideRequest();
        rideRequest.setRouteOffer(routeOffer);
        rideRequest.setPassenger(user);
        rideRequest.setContext(routeOffer.getContext());
        rideRequest.setOriginStop(selectedOriginStop);
        rideRequest.setDestinationStop(selectedDestinationStop);
        rideRequest.setRequestedSeats(requestedSeats);
        applyRouteMatchToRideRequest(rideRequest, routeMatch);
        rideRequest.setStatus(RideRequestStatus.PENDING);
        rideRequest.setEvent(routeOffer.getEvent());
        rideRequest.setCompany(routeOffer.getCompany());
        rideRequest.setCreatedAt(LocalDateTime.now());
        RideRequest savedRequest = rideRequestRepository.save(rideRequest);
        push(routeOffer.getDriver().getId(), "Yeni yolcu talebi",
                user.getFullName() + " rotana katılmak istiyor.", "request-" + savedRequest.getId());
        return toRideRequestResponse(savedRequest);
    }

    @Transactional(readOnly = true)
    public List<RideRequestResponseDTO> listRelevantRideRequests(User user) {
        boolean approvedDriver = driverProfileRepository.findByUserId(user.getId())
                .map(driverProfile -> driverProfile.getStatus() == DriverApplicationStatus.APPROVED)
                .orElse(false);

        List<RideRequest> rideRequests = approvedDriver
                ? rideRequestRepository.findAllByRouteOffer_Driver_IdOrderByCreatedAtDesc(user.getId())
                : rideRequestRepository.findAllByPassengerIdOrderByCreatedAtDesc(user.getId());

        return rideRequests.stream()
                .map(rideRequest -> toRideRequestResponse(rideRequest, user))
                .collect(Collectors.toList());
    }

    /**
     * Sürücü, yolcunun ekranındaki 4 haneli PIN'i girer → biniş onaylanır. Yanlış araca binmeyi ve
     * "binmeden puan" istismarını önler. 5 yanlış denemede kilitlenir (yolcu yeniden talep etmeli).
     */
    @Transactional(noRollbackFor = com.startup.social.exception.ApiException.class)
    public RideRequestResponseDTO confirmBoardingWithPin(User driver, Long rideRequestId, String pin) {
        RideRequest rideRequest = lockRideRequest(rideRequestId);
        if (!rideRequest.getRouteOffer().getDriver().getId().equals(driver.getId())) {
            throw new ForbiddenException("Only the route driver can enter the boarding PIN");
        }
        ensureCurrentStatus(rideRequest, RideRequestStatus.APPROVED, "Only approved ride requests can be boarded");
        tripSessionRepository
                .findFirstByRouteOffer_IdAndStatusOrderByStartedAtDesc(rideRequest.getRouteOffer().getId(), TripSessionStatus.STARTED)
                .orElseThrow(() -> new ConflictException("NO_ACTIVE_TRIP", "Boarding can only be confirmed during an active trip"));
        if (rideRequest.getPassengerBoardedAt() != null) {
            return toRideRequestResponse(rideRequest, driver);
        }
        int attempts = rideRequest.getBoardingPinAttempts() == null ? 0 : rideRequest.getBoardingPinAttempts();
        if (attempts >= MAX_BOARDING_PIN_ATTEMPTS) {
            throw new ConflictException("PIN_LOCKED", "Çok fazla yanlış deneme. Yolcu talebi iptal edip yeniden göndermeli.");
        }
        if (rideRequest.getBoardingPin() == null || pin == null
                || !java.security.MessageDigest.isEqual(rideRequest.getBoardingPin().getBytes(), pin.trim().getBytes())) {
            rideRequest.setBoardingPinAttempts(attempts + 1);
            rideRequestRepository.save(rideRequest);
            throw new BadRequestException("WRONG_PIN", "PIN yanlış (" + (MAX_BOARDING_PIN_ATTEMPTS - attempts - 1) + " deneme kaldı)");
        }
        rideRequest.setPassengerBoardedAt(LocalDateTime.now());
        return toRideRequestResponse(rideRequestRepository.save(rideRequest), driver);
    }

    private static String newBoardingPin() {
        return String.format("%04d", PIN_RANDOM.nextInt(10_000));
    }

    /**
     * Yolcu "bindim" onayi. Yalnizca talebin yolcusu, onayli talepte ve yolculuk aktifken verebilir.
     * Puan bu onaya baglidir; boylece sürücü tek basina "tamamlandi" diyerek puan toplayamaz.
     */
    @Transactional
    public RideRequestResponseDTO confirmBoarding(User user, Long rideRequestId) {
        RideRequest rideRequest = lockRideRequest(rideRequestId);

        if (!rideRequest.getPassenger().getId().equals(user.getId())) {
            throw new ForbiddenException("Only the passenger can confirm boarding");
        }
        if (featureOn("boarding-pin")) {
            throw new ConflictException("PIN_REQUIRED", "Binişi sürücü, ekranındaki PIN'i girerek onaylar");
        }
        ensureCurrentStatus(rideRequest, RideRequestStatus.APPROVED, "Only approved ride requests can be boarded");
        tripSessionRepository
                .findFirstByRouteOffer_IdAndStatusOrderByStartedAtDesc(rideRequest.getRouteOffer().getId(), TripSessionStatus.STARTED)
                .orElseThrow(() -> new ConflictException("NO_ACTIVE_TRIP", "Boarding can only be confirmed during an active trip"));

        if (rideRequest.getPassengerBoardedAt() == null) {
            rideRequest.setPassengerBoardedAt(LocalDateTime.now());
            rideRequest = rideRequestRepository.save(rideRequest);
        }
        return toRideRequestResponse(rideRequest, user);
    }

    @Transactional
    public RideRequestResponseDTO updateRideRequestStatus(User user, Long rideRequestId, RideRequestStatus nextStatus) {
        RideRequest rideRequest = lockRideRequest(rideRequestId);

        RideRequestStatus previousStatus = rideRequest.getStatus();
        boolean isDriver = rideRequest.getRouteOffer().getDriver().getId().equals(user.getId());
        boolean isPassenger = rideRequest.getPassenger().getId().equals(user.getId());

        switch (nextStatus) {
            case APPROVED -> {
                if (!isDriver) {
                    throw new ForbiddenException("Only the route driver can approve ride requests");
                }
                ensureCurrentStatus(rideRequest, RideRequestStatus.PENDING, "Only pending ride requests can be approved");
            }
            case COMPLETED -> {
                if (!isDriver) {
                    throw new ForbiddenException("Only the route driver can complete ride requests");
                }
                ensureCurrentStatus(rideRequest, RideRequestStatus.APPROVED, "Only approved ride requests can be completed");
            }
            case REJECTED -> {
                if (!isDriver) {
                    throw new ForbiddenException("Only the route driver can reject ride requests");
                }
                ensureCurrentStatus(rideRequest, RideRequestStatus.PENDING, "Only pending ride requests can be rejected");
            }
            case CANCELLED -> {
                if (!isPassenger && !isDriver) {
                    throw new ForbiddenException("Only the passenger or the driver can cancel this ride request");
                }
                if (rideRequest.getStatus() == RideRequestStatus.COMPLETED) {
                    throw new ConflictException("Completed ride requests cannot be cancelled");
                }
            }
            default -> throw new BadRequestException("Unsupported ride request status: " + nextStatus);
        }

        rideRequest.setStatus(nextStatus);
        if (nextStatus == RideRequestStatus.APPROVED) {
            rideRequest.setBoardingPin(newBoardingPin());
            rideRequest.setBoardingPinAttempts(0);
        }
        RideRequest savedRideRequest = rideRequestRepository.save(rideRequest);
        // Geometriyi yalnızca rotanın waypoint kümesi gerçekten değişebildiğinde yeniden çiz.
        // PENDING bir talebi iptal/red etmek waypoint'leri etkilemez (PENDING zaten waypoint değil);
        // gereksiz recompute, az önce geçerli olan yolcu pickup'ını rotadan uzaklaştırıp
        // "iptal edince tekrar talep oluşturulamıyor" durumuna yol açıyordu.
        boolean stopSetMayChange = nextStatus == RideRequestStatus.APPROVED
                || nextStatus == RideRequestStatus.COMPLETED
                || (EnumSet.of(RideRequestStatus.CANCELLED, RideRequestStatus.REJECTED).contains(nextStatus)
                        && previousStatus == RideRequestStatus.APPROVED);
        if (stopSetMayChange) {
            refreshRouteGeometryWithApprovedStops(savedRideRequest.getRouteOffer(), true);
        }

        if (nextStatus == RideRequestStatus.APPROVED) {
            push(savedRideRequest.getPassenger().getId(), "Talebin kabul edildi",
                    savedRideRequest.getRouteOffer().getDriver().getFullName() + " seni alacak. Biniş noktasını kontrol et.",
                    "request-" + savedRideRequest.getId());
        } else if (nextStatus == RideRequestStatus.REJECTED) {
            push(savedRideRequest.getPassenger().getId(), "Talebin kabul edilmedi",
                    "Başka bir sürücü deneyebilirsin.", "request-" + savedRideRequest.getId());
        } else if (nextStatus == RideRequestStatus.CANCELLED && isDriver && previousStatus == RideRequestStatus.APPROVED) {
            push(savedRideRequest.getPassenger().getId(), "Sürücü yolculuğu iptal etti",
                    "Başka bir sürücü arayabilirsin.", "request-" + savedRideRequest.getId());
        }

        int awardedPoints = 0;
        if (nextStatus == RideRequestStatus.COMPLETED) {
            awardedPoints = driverPointService.awardPointsForCompletedRide(savedRideRequest);
            if (referralService != null) {
                referralService.onRideCompleted(savedRideRequest);
            }
        }

        RideRequestResponseDTO response = toRideRequestResponse(savedRideRequest, user);
        response.setDriverRewardPointsAwarded(awardedPoints);

        DriverProfile driverProfile = driverProfileRepository.findByUserId(savedRideRequest.getRouteOffer().getDriver().getId())
                .orElse(null);
        if (driverProfile != null) {
            response.setDriverRewardPointBalance(driverProfile.getRewardPointBalance());
        }
        return response;
    }

    private void ensureSubscriptionIfRequired(User user, ContextType context) {
        if (context == ContextType.COMPANY) {
            return;
        }

        Subscription activeSubscription = subscriptionRepository
                .findFirstByUserIdAndStatusOrderByEndDateDesc(user.getId(), "ACTIVE")
                .filter(subscription -> subscription.getEndDate().isAfter(LocalDateTime.now()))
                .orElseThrow(() -> new ForbiddenException("SUBSCRIPTION_REQUIRED", "Active subscription is required for individual ride requests"));

        if (!"ACTIVE".equals(activeSubscription.getStatus())) {
            throw new ForbiddenException("SUBSCRIPTION_REQUIRED", "Active subscription is required for individual ride requests");
        }
    }

    private void ensureCurrentStatus(RideRequest rideRequest,
                                     RideRequestStatus expectedStatus,
                                     String message) {
        if (rideRequest.getStatus() != expectedStatus) {
            throw new ConflictException(message);
        }
    }

    private DriverProfile requireApprovedDriver(User user) {
        DriverProfile driverProfile = driverProfileRepository.findByUserId(user.getId())
                .orElseThrow(() -> new ForbiddenException("DRIVER_PROFILE_REQUIRED", "Approved driver profile is required to create a route"));

        if (driverProfile.getStatus() != DriverApplicationStatus.APPROVED) {
            throw new ForbiddenException("DRIVER_NOT_APPROVED", "Driver profile must be approved before publishing a route");
        }
        return driverProfile;
    }

    private ContextType resolveContext(String rawContext) {
        if (rawContext == null || rawContext.isBlank()) {
            throw new BadRequestException("Route context is required");
        }
        return EnumParam.parse(ContextType.class, rawContext, "context");
    }

    private VirtualStop findStop(Long stopId, String label) {
        if (stopId == null) {
            throw new BadRequestException("Selected " + label + " stop is required");
        }
        return virtualStopRepository.findById(stopId)
                .orElseThrow(() -> new NotFoundException(capitalize(label) + " stop not found"));
    }

    private VirtualStop resolveRouteStop(User user,
                                         ContextType context,
                                         Optional<CompanyMembership> membership,
                                         Long stopId,
                                         Double latitude,
                                         Double longitude,
                                         String stopName,
                                         String fallbackName,
                                         String label) {
        if (stopId != null) {
            return findStop(stopId, label);
        }
        validateCoordinate(latitude, longitude, label);

        return virtualStopRepository
                .findFirstByCreatedBy_IdAndTemporaryStopTrueAndLatitudeBetweenAndLongitudeBetween(
                        user.getId(),
                        latitude - TEMPORARY_STOP_COORDINATE_TOLERANCE,
                        latitude + TEMPORARY_STOP_COORDINATE_TOLERANCE,
                        longitude - TEMPORARY_STOP_COORDINATE_TOLERANCE,
                        longitude + TEMPORARY_STOP_COORDINATE_TOLERANCE
                )
                .map(stop -> updateTemporaryRouteStop(stop, user, context, membership, latitude, longitude, stopName, fallbackName))
                .orElseGet(() -> updateTemporaryRouteStop(new VirtualStop(), user, context, membership, latitude, longitude, stopName, fallbackName));
    }

    private VirtualStop updateTemporaryRouteStop(VirtualStop stop,
                                                 User user,
                                                 ContextType context,
                                                 Optional<CompanyMembership> membership,
                                                 Double latitude,
                                                 Double longitude,
                                                 String stopName,
                                                 String fallbackName) {
        stop.setName(resolveTemporaryStopName(stopName, fallbackName));
        stop.setLatitude(latitude);
        stop.setLongitude(longitude);
        stop.setRadiusMeters(DEFAULT_STOP_RADIUS_METERS);
        stop.setActive(true);
        stop.setTemporaryStop(true);
        stop.setCreatedBy(user);
        stop.setEvent(null);
        if (context == ContextType.COMPANY) {
            CompanyMembership companyMembership = membership
                    .orElseThrow(() -> new ForbiddenException("COMPANY_MEMBERSHIP_REQUIRED", "Company routes require an active company membership"));
            stop.setStopType(StopType.COMPANY);
            stop.setCompany(companyMembership.getCompany());
        } else {
            stop.setStopType(StopType.PUBLIC);
            stop.setCompany(null);
        }
        return virtualStopRepository.save(stop);
    }

    private VirtualStop resolveTransientRouteStop(User user,
                                                  ContextType context,
                                                  Optional<CompanyMembership> membership,
                                                  Long stopId,
                                                  Double latitude,
                                                  Double longitude,
                                                  String stopName,
                                                  String fallbackName,
                                                  String label) {
        if (stopId != null) {
            return findStop(stopId, label);
        }
        validateCoordinate(latitude, longitude, label);

        VirtualStop stop = new VirtualStop();
        stop.setName(resolveTemporaryStopName(stopName, fallbackName));
        stop.setLatitude(latitude);
        stop.setLongitude(longitude);
        stop.setRadiusMeters(DEFAULT_STOP_RADIUS_METERS);
        stop.setActive(true);
        stop.setTemporaryStop(true);
        stop.setCreatedBy(user);
        if (context == ContextType.COMPANY) {
            CompanyMembership companyMembership = membership
                    .orElseThrow(() -> new ForbiddenException("COMPANY_MEMBERSHIP_REQUIRED", "Company routes require an active company membership"));
            stop.setStopType(StopType.COMPANY);
            stop.setCompany(companyMembership.getCompany());
        } else {
            stop.setStopType(StopType.PUBLIC);
            stop.setCompany(null);
        }
        return stop;
    }

    private String resolveTemporaryStopName(String stopName, String fallbackName) {
        if (stopName == null || stopName.isBlank()) {
            return fallbackName;
        }
        return stopName.trim();
    }

    private int normalizeAvailableSeats(int requestedSeats) {
        if (requestedSeats <= 0) {
            return 4;
        }
        return Math.min(requestedSeats, 6);
    }

    private List<RouteCandidateResult> buildRouteCandidates(ContextType context,
                                                            Optional<CompanyMembership> membership,
                                                            VirtualStop originStop,
                                                            VirtualStop destinationStop) {
        List<VirtualStop> stops = routeCandidateStops(context, membership, originStop, destinationStop);
        List<RouteGeometryResult> geometries = routeGeometryService.computeRouteCandidates(originStop, destinationStop, List.of());
        List<RouteCandidateResult> candidates = new ArrayList<>();

        // Sıra Google'ın sırası: ilk rota Google'ın önerisi (Google Maps'teki gibi varsayılan),
        // sonrakiler alternatif. Durak sayısına göre yeniden SIRALAMIYORUZ; sürücü her rotanın
        // durak sayısını haritada ve listede görüp kendisi seçer.
        for (int index = 0; index < geometries.size(); index += 1) {
            RouteGeometryResult geometry = geometries.get(index);
            candidates.add(scoreRouteCandidate(geometry, stops, index));
        }
        return candidates;
    }

    private List<VirtualStop> routeCandidateStops(ContextType context,
                                                  Optional<CompanyMembership> membership,
                                                  VirtualStop originStop,
                                                  VirtualStop destinationStop) {
        return virtualStopRepository.findAll().stream()
                .filter(VirtualStop::isActive)
                .filter(stop -> stopVisibleToContext(stop, context, membership))
                .filter(stop -> !sameStop(stop, originStop))
                .filter(stop -> !sameStop(stop, destinationStop))
                .filter(stop -> RoutePolylineMatcher.distanceMeters(
                        stop.getLatitude(),
                        stop.getLongitude(),
                        originStop.getLatitude(),
                        originStop.getLongitude()
                ) > DEFAULT_STOP_RADIUS_METERS)
                .filter(stop -> RoutePolylineMatcher.distanceMeters(
                        stop.getLatitude(),
                        stop.getLongitude(),
                        destinationStop.getLatitude(),
                        destinationStop.getLongitude()
                ) > DEFAULT_STOP_RADIUS_METERS)
                .toList();
    }

    private boolean stopVisibleToContext(VirtualStop stop,
                                         ContextType context,
                                         Optional<CompanyMembership> membership) {
        if (context == ContextType.COMPANY) {
            if (membership.isEmpty()) {
                return false;
            }
            Long companyId = membership.get().getCompany().getId();
            return (stop.getCompany() != null && stop.getCompany().getId().equals(companyId))
                    || (stop.getEvent() != null
                    && stop.getEvent().getCompany() != null
                    && stop.getEvent().getCompany().getId().equals(companyId));
        }
        return stop.getCompany() == null
                && (stop.getEvent() == null || stop.getEvent().getContext() == ContextType.INDIVIDUAL);
    }

    private boolean sameStop(VirtualStop left, VirtualStop right) {
        if (left == null || right == null) {
            return false;
        }
        if (left.getId() != null && right.getId() != null) {
            return left.getId().equals(right.getId());
        }
        return Math.abs(left.getLatitude() - right.getLatitude()) < 0.00001
                && Math.abs(left.getLongitude() - right.getLongitude()) < 0.00001;
    }

    private RouteCandidateResult scoreRouteCandidate(RouteGeometryResult geometry,
                                                     List<VirtualStop> stops,
                                                     int index) {
        List<Long> coveredStopIds = new ArrayList<>();
        List<String> coveredStopNames = new ArrayList<>();
        List<RouteGeometryPointDTO> routePath = geometry.routePath() == null ? List.of() : geometry.routePath();

        if (routePath.size() >= 2) {
            for (VirtualStop stop : stops) {
                // Otoyolun yanındaki ama otoyoldan ulaşılamayan duraklar "kapsanan" sayılmasın
                RoutePolylineMatch match = RoutePolylineMatcher.findNearestAllowedPoint(
                        routePath,
                        stop.getLatitude(),
                        stop.getLongitude(),
                        geometry.noStopRanges()
                );
                if (match.distanceMeters() <= ROUTE_CANDIDATE_STOP_COVERAGE_METERS) {
                    if (stop.getId() != null) {
                        coveredStopIds.add(stop.getId());
                    }
                    coveredStopNames.add(stop.getName());
                }
            }
        }

        return new RouteCandidateResult(
                candidateKey(geometry),
                candidateLabel(geometry, index),
                geometry,
                coveredStopNames.size(),
                coveredStopIds,
                coveredStopNames,
                candidateWarning(coveredStopNames.size()),
                index == 0 && !"LOCAL_ROUTE_FALLBACK".equals(geometry.provider())
        );
    }

    private String candidateKey(RouteGeometryResult geometry) {
        String source = geometry.provider() == null ? "" : geometry.provider();
        String polyline = geometry.encodedPolyline() == null ? "" : geometry.encodedPolyline();
        String rawKey = source + "|" + (polyline.isBlank() ? routePathSignature(geometry.routePath()) : polyline);
        return UUID.nameUUIDFromBytes(rawKey.getBytes(StandardCharsets.UTF_8)).toString();
    }

    private String routePathSignature(List<RouteGeometryPointDTO> routePath) {
        if (routePath == null || routePath.isEmpty()) {
            return "";
        }
        RouteGeometryPointDTO first = routePath.getFirst();
        RouteGeometryPointDTO middle = routePath.get(routePath.size() / 2);
        RouteGeometryPointDTO last = routePath.getLast();
        return roundedRoutePoint(first) + "|" + roundedRoutePoint(middle) + "|" + roundedRoutePoint(last);
    }

    private String roundedRoutePoint(RouteGeometryPointDTO point) {
        return String.format(Locale.ROOT, "%.5f,%.5f", point.getLatitude(), point.getLongitude());
    }

    private String candidateLabel(RouteGeometryResult geometry, int index) {
        if (index == 0) {
            return "Onerilen rota";
        }
        if ("GOOGLE_ROUTES_AVOID_HIGHWAYS".equals(geometry.provider())) {
            return "Otobandan kacan alternatif";
        }
        return "Alternatif " + index;
    }

    private String candidateWarning(int coveredStopCount) {
        if (coveredStopCount <= 0) {
            return "Durak kapsami yok; otoban agirlikli olabilir.";
        }
        if (coveredStopCount < 2) {
            return "Durak kapsami zayif; surucu isterse secebilir.";
        }
        return null;
    }

    private RouteMatchResponseDTO computeRouteMatchForRequest(RouteOffer routeOffer,
                                                              TripSession activeTrip,
                                                              RideRequestCreateRequestDTO request,
                                                              int requestedSeats) {
        RouteMatchRequestDTO matchRequest = new RouteMatchRequestDTO();
        matchRequest.setContext(routeOffer.getContext().name());
        matchRequest.setPickupLatitude(request.getPickupLatitude());
        matchRequest.setPickupLongitude(request.getPickupLongitude());
        matchRequest.setDestinationLatitude(request.getDestinationLatitude());
        matchRequest.setDestinationLongitude(request.getDestinationLongitude());
        matchRequest.setRequestedSeats(requestedSeats);

        // Talep oluştururken de arama (matchRoutes) ile AYNI yürüme eşiğini kullan;
        // aksi halde geniş yarıçapla bulunan eşleşme dar varsayılanla PICKUP_TOO_FAR olur.
        int maxPickupWalkMeters = normalizeMaxWalkMeters(request.getMaxPickupWalkMeters(), DEFAULT_MAX_PICKUP_WALK_METERS);
        int maxDestinationWalkMeters = normalizeMaxWalkMeters(request.getMaxDestinationWalkMeters(), DEFAULT_MAX_DESTINATION_WALK_METERS);

        RoadSnapResult pickupSnap = roadSnapService.snapToNearestRoad(
                request.getPickupLatitude(),
                request.getPickupLongitude()
        );
        RoadSnapResult destinationSnap = roadSnapService.snapToNearestRoad(
                request.getDestinationLatitude(),
                request.getDestinationLongitude()
        );

        return buildRouteMatchResponse(
                routeOffer,
                activeTrip,
                matchRequest,
                pickupSnap,
                destinationSnap,
                requestedSeats,
                maxPickupWalkMeters,
                maxDestinationWalkMeters
        );
    }

    private RouteMatchResponseDTO buildRouteMatchResponse(RouteOffer routeOffer,
                                                          TripSession activeTrip,
                                                          RouteMatchRequestDTO request,
                                                          RoadSnapResult pickupSnap,
                                                          RoadSnapResult destinationSnap,
                                                          int requestedSeats,
                                                          int maxPickupWalkMeters,
                                                          int maxDestinationWalkMeters) {
        List<RouteGeometryPointDTO> routePath = routePathForMatching(routeOffer);
        RouteMatchResponseDTO dto = baseRouteMatchResponse(routeOffer, activeTrip, request, pickupSnap, destinationSnap, requestedSeats, routePath);
        if (routePath.size() < 2) {
            dto.setRequestable(false);
            dto.setRejectionReason("ROUTE_GEOMETRY_MISSING");
            dto.setMatchQuality("UNAVAILABLE");
            return dto;
        }

        // Biniş/iniş noktası: önce rotadaki ESHOT durağı, sonra ana cadde, son çare ara sokak.
        // Otoyol/rampa/kavşak/köprü/tünel kesin yasak; hızlı yollarda yalnızca durak cebi (bkz. StopPointSelector).
        List<NoStopRange> noStopRanges = new ArrayList<>(readNoStopRanges(routeOffer));
        if (stopHazardService != null) {
            noStopRanges.addAll(stopHazardService.rangesFor(routePath)); // sürücülerin "burada durulmaz" bildirimleri
        }
        Optional<StopPointSelector.StopPoint> pickupPoint = StopPointSelector.select(
                routePath, noStopRanges,
                nearbyBusStops(request.getPickupLatitude(), request.getPickupLongitude(), maxPickupWalkMeters),
                request.getPickupLatitude(), request.getPickupLongitude(), maxPickupWalkMeters);
        Optional<StopPointSelector.StopPoint> dropoffPoint = StopPointSelector.select(
                routePath, noStopRanges,
                nearbyBusStops(request.getDestinationLatitude(), request.getDestinationLongitude(), maxDestinationWalkMeters),
                request.getDestinationLatitude(), request.getDestinationLongitude(), maxDestinationWalkMeters);
        if (pickupPoint.isEmpty() || dropoffPoint.isEmpty()) {
            dto.setRequestable(false);
            dto.setRejectionReason("NO_SAFE_STOP_POINT");
            dto.setMatchQuality("UNAVAILABLE");
            return dto;
        }
        StopPointSelector.StopPoint pickup = pickupPoint.get();
        StopPointSelector.StopPoint dropoff = dropoffPoint.get();
        RoutePolylineMatch pickupMatch = new RoutePolylineMatch(pickup.latitude(), pickup.longitude(), pickup.walkMeters(), pickup.offsetMeters());
        RoutePolylineMatch dropoffMatch = new RoutePolylineMatch(dropoff.latitude(), dropoff.longitude(), dropoff.walkMeters(), dropoff.offsetMeters());
        dto.setPickupPointType(pickup.type().name());
        dto.setPickupPointName(pickup.name());
        dto.setDropoffPointType(dropoff.type().name());
        dto.setDropoffPointName(dropoff.name());
        dto.setWalkDistanceSource("STRAIGHT_LINE");

        int pickupWalkMeters = (int) Math.round(RoutePolylineMatcher.distanceMeters(
                request.getPickupLatitude(),
                request.getPickupLongitude(),
                pickupMatch.latitude(),
                pickupMatch.longitude()
        ));
        int destinationWalkMeters = (int) Math.round(RoutePolylineMatcher.distanceMeters(
                request.getDestinationLatitude(),
                request.getDestinationLongitude(),
                dropoffMatch.latitude(),
                dropoffMatch.longitude()
        ));
        int reservedSeats = reservedSeatCount(routeOffer);
        int remainingSeats = Math.max(0, routeOffer.getAvailableSeats() - reservedSeats);

        dto.setPickupLatitude(pickupMatch.latitude());
        dto.setPickupLongitude(pickupMatch.longitude());
        dto.setDropoffLatitude(dropoffMatch.latitude());
        dto.setDropoffLongitude(dropoffMatch.longitude());
        dto.setPickupWalkMeters(pickupWalkMeters);
        dto.setDestinationWalkMeters(destinationWalkMeters);
        dto.setPickupRouteOffsetMeters(pickupMatch.offsetMeters());
        dto.setDropoffRouteOffsetMeters(dropoffMatch.offsetMeters());
        dto.setReservedSeats(reservedSeats);
        dto.setRemainingSeats(remainingSeats);
        dto.setMatchQuality(classifyMatchQuality(
                pickupWalkMeters,
                destinationWalkMeters,
                pickupMatch.offsetMeters(),
                dropoffMatch.offsetMeters()
        ));
        dto.setRejectionReason(routeMatchRejectionReason(
                requestedSeats,
                remainingSeats,
                pickupWalkMeters,
                destinationWalkMeters,
                pickupMatch.offsetMeters(),
                dropoffMatch.offsetMeters(),
                maxPickupWalkMeters,
                maxDestinationWalkMeters
        ));
        if (dto.getRejectionReason() == null) {
            applyRealWalkingDistances(dto, request, maxPickupWalkMeters, maxDestinationWalkMeters);
        }
        dto.setRequestable(dto.getRejectionReason() == null);
        return dto;
    }

    /** Yürüme sınırı kuş uçuşu yarıçaptır; gerçek yaya yolu en fazla bu kadar uzun olabilir. */
    private static final double MAX_WALK_DETOUR_FACTOR = 1.5;
    private static final int MAX_WALK_DETOUR_EXTRA_METERS = 250;

    private List<BusStopIndex.BusStop> nearbyBusStops(double latitude, double longitude, int radiusMeters) {
        return busStopIndex == null ? List.of() : busStopIndex.within(latitude, longitude, radiusMeters);
    }

    /**
     * Uygun görünen eşleşmede kuş uçuşu mesafeyi Google'ın gerçek yaya rotasıyla değiştirir.
     * Gerçek yol çok uzunsa (otoyolun karşısı, karşıya geçit yok) eşleşme reddedilir.
     */
    private void applyRealWalkingDistances(RouteMatchResponseDTO dto,
                                           RouteMatchRequestDTO request,
                                           int maxPickupWalkMeters,
                                           int maxDestinationWalkMeters) {
        if (walkingDistanceService == null) {
            return;
        }
        Optional<WalkingDistanceService.WalkRoute> pickupWalk = walkingDistanceService.walkingRoute(
                request.getPickupLatitude(), request.getPickupLongitude(), dto.getPickupLatitude(), dto.getPickupLongitude());
        Optional<WalkingDistanceService.WalkRoute> destinationWalk = walkingDistanceService.walkingRoute(
                dto.getDropoffLatitude(), dto.getDropoffLongitude(), request.getDestinationLatitude(), request.getDestinationLongitude());
        if (pickupWalk.isEmpty() || destinationWalk.isEmpty()) {
            return;
        }
        dto.setPickupWalkMeters(pickupWalk.get().meters());
        dto.setDestinationWalkMeters(destinationWalk.get().meters());
        dto.setPickupWalkPolyline(pickupWalk.get().encodedPolyline());
        dto.setDropoffWalkPolyline(destinationWalk.get().encodedPolyline());
        dto.setWalkDistanceSource("GOOGLE_WALKING");
        if (pickupWalk.get().meters() > walkLimit(maxPickupWalkMeters)) {
            dto.setRejectionReason("PICKUP_TOO_FAR");
        } else if (destinationWalk.get().meters() > walkLimit(maxDestinationWalkMeters)) {
            dto.setRejectionReason("DESTINATION_TOO_FAR");
        }
    }

    private static int walkLimit(int maxStraightLineMeters) {
        return (int) Math.max(maxStraightLineMeters * MAX_WALK_DETOUR_FACTOR, maxStraightLineMeters + MAX_WALK_DETOUR_EXTRA_METERS);
    }

    private RouteMatchResponseDTO baseRouteMatchResponse(RouteOffer routeOffer,
                                                         TripSession activeTrip,
                                                         RouteMatchRequestDTO request,
                                                         RoadSnapResult pickupSnap,
                                                         RoadSnapResult destinationSnap,
                                                         int requestedSeats,
                                                         List<RouteGeometryPointDTO> routePath) {
        RouteMatchResponseDTO dto = new RouteMatchResponseDTO();
        dto.setRouteOfferId(routeOffer.getId());
        dto.setActiveTripId(activeTrip.getId());
        dto.setDriverId(routeOffer.getDriver().getId());
        dto.setDriverName(routeOffer.getDriver().getFullName());
        dto.setContext(routeOffer.getContext().name());
        dto.setActiveTripStartedAt(activeTrip.getStartedAt());
        dto.setRouteOriginStopId(routeOffer.getOriginStop().getId());
        dto.setRouteOriginStopName(routeOffer.getOriginStop().getName());
        dto.setRouteOriginLatitude(routeOffer.getOriginStop().getLatitude());
        dto.setRouteOriginLongitude(routeOffer.getOriginStop().getLongitude());
        dto.setRouteDestinationStopId(routeOffer.getDestinationStop().getId());
        dto.setRouteDestinationStopName(routeOffer.getDestinationStop().getName());
        dto.setRouteDestinationLatitude(routeOffer.getDestinationStop().getLatitude());
        dto.setRouteDestinationLongitude(routeOffer.getDestinationStop().getLongitude());
        dto.setAvailableSeats(routeOffer.getAvailableSeats());
        dto.setRequestedSeats(requestedSeats);
        dto.setRequestedPickupLatitude(request.getPickupLatitude());
        dto.setRequestedPickupLongitude(request.getPickupLongitude());
        dto.setRequestedDestinationLatitude(request.getDestinationLatitude());
        dto.setRequestedDestinationLongitude(request.getDestinationLongitude());
        dto.setPickupSnapProvider(pickupSnap.provider());
        dto.setDestinationSnapProvider(destinationSnap.provider());
        dto.setPickupSnappedToRoad(pickupSnap.snappedToRoad());
        dto.setDestinationSnappedToRoad(destinationSnap.snappedToRoad());
        dto.setRouteDistanceMeters(routeOffer.getRouteDistanceMeters());
        dto.setRouteDurationSeconds(routeOffer.getRouteDurationSeconds());
        dto.setRoutingProvider(routeOffer.getRoutingProvider());
        dto.setRouteEncodedPolyline(routeOffer.getRouteEncodedPolyline());
        dto.setRoutePath(routePath);
        return dto;
    }

    private List<RouteGeometryPointDTO> routePathForMatching(RouteOffer routeOffer) {
        List<RouteGeometryPointDTO> routePath = readRoutePath(routeOffer);
        if (routePath.size() >= 2) {
            return routePath;
        }

        RouteGeometryResult routeGeometry = routeGeometryService.computeRoute(
                routeOffer.getOriginStop(),
                routeOffer.getDestinationStop(),
                List.of()
        );
        applyRouteGeometry(routeOffer, routeGeometry);
        routeOfferRepository.save(routeOffer);
        return routeGeometry.routePath() == null ? List.of() : routeGeometry.routePath();
    }

    private String routeMatchRejectionReason(int requestedSeats,
                                             int remainingSeats,
                                             int pickupWalkMeters,
                                             int destinationWalkMeters,
                                             int pickupRouteOffsetMeters,
                                             int dropoffRouteOffsetMeters,
                                             int maxPickupWalkMeters,
                                             int maxDestinationWalkMeters) {
        if (remainingSeats < requestedSeats) {
            return "NO_SEATS";
        }
        if (pickupRouteOffsetMeters + MIN_PICKUP_DROPOFF_ROUTE_GAP_METERS > dropoffRouteOffsetMeters) {
            return "ROUTE_ORDER_MISMATCH";
        }
        if (pickupWalkMeters > maxPickupWalkMeters) {
            return "PICKUP_TOO_FAR";
        }
        if (destinationWalkMeters > maxDestinationWalkMeters) {
            return "DESTINATION_TOO_FAR";
        }
        return null;
    }

    private String classifyMatchQuality(int pickupWalkMeters,
                                        int destinationWalkMeters,
                                        int pickupRouteOffsetMeters,
                                        int dropoffRouteOffsetMeters) {
        if (pickupRouteOffsetMeters + MIN_PICKUP_DROPOFF_ROUTE_GAP_METERS > dropoffRouteOffsetMeters) {
            return "WRONG_DIRECTION";
        }

        int worstWalkMeters = Math.max(pickupWalkMeters, destinationWalkMeters);
        if (worstWalkMeters <= 250) {
            return "EXCELLENT";
        }
        if (worstWalkMeters <= 600) {
            return "GOOD";
        }
        if (worstWalkMeters <= 1_000) {
            return "FAIR";
        }
        return "FAR";
    }

    private boolean routeVisibleToPassenger(RouteOffer routeOffer,
                                            ContextType context,
                                            Optional<CompanyMembership> membership) {
        if (context == ContextType.COMPANY) {
            return membership.isPresent()
                    && routeOffer.getCompany() != null
                    && routeOffer.getCompany().getId().equals(membership.get().getCompany().getId());
        }
        return !routeOffer.isCompanyOnly();
    }

    /**
     * Bir rotanın bütün değişiklikleri (talep, onay, PIN, biniş, tamamlama, sefer bitişi) tek sıradan geçer:
     * önce rota satırı kilitlenir, talep ondan sonra okunur. Aynı anda gelen ikinci istek güncel durumu görür.
     */
    private RideRequest lockRideRequest(Long rideRequestId) {
        rideRequestRepository.findRouteOfferIdById(rideRequestId).ifPresent(routeOfferRepository::findByIdForUpdate);
        return rideRequestRepository.findById(rideRequestId)
                .orElseThrow(() -> new NotFoundException("Ride request not found with id: " + rideRequestId));
    }

    private int reservedSeatCount(RouteOffer routeOffer) {
        return rideRequestRepository.findAllByRouteOfferId(routeOffer.getId()).stream()
                .filter(existing -> EnumSet.of(RideRequestStatus.PENDING, RideRequestStatus.APPROVED).contains(existing.getStatus()))
                .mapToInt(RideRequest::getRequestedSeats)
                .sum();
    }

    private boolean hasCoordinateRideRequest(RideRequestCreateRequestDTO request) {
        return request.getPickupLatitude() != null
                || request.getPickupLongitude() != null
                || request.getDestinationLatitude() != null
                || request.getDestinationLongitude() != null;
    }

    private void requireCompleteCoordinateRideRequest(RideRequestCreateRequestDTO request) {
        validateCoordinate(request.getPickupLatitude(), request.getPickupLongitude(), "pickup");
        validateCoordinate(request.getDestinationLatitude(), request.getDestinationLongitude(), "destination");
    }

    private void validateCoordinate(Double latitude, Double longitude, String label) {
        if (latitude == null || longitude == null) {
            throw new BadRequestException(capitalize(label) + " latitude and longitude are required");
        }
        if (latitude < -90 || latitude > 90) {
            throw new BadRequestException(capitalize(label) + " latitude is outside the valid range");
        }
        if (longitude < -180 || longitude > 180) {
            throw new BadRequestException(capitalize(label) + " longitude is outside the valid range");
        }
    }

    private int normalizeRequestedSeats(Integer requestedSeats) {
        if (requestedSeats == null || requestedSeats <= 0) {
            return DEFAULT_REQUESTED_SEATS;
        }
        return requestedSeats;
    }

    private int normalizeMaxWalkMeters(Integer requestedMaxWalkMeters, int defaultValue) {
        if (requestedMaxWalkMeters == null || requestedMaxWalkMeters <= 0) {
            return defaultValue;
        }
        return requestedMaxWalkMeters;
    }

    private int nullableMeters(Integer meters) {
        return meters == null ? Integer.MAX_VALUE / 4 : meters;
    }

    private VirtualStop createMatchedVirtualStop(User user,
                                                 RouteOffer routeOffer,
                                                 String name,
                                                 Double latitude,
                                                 Double longitude) {
        VirtualStop virtualStop = new VirtualStop();
        virtualStop.setName(name);
        virtualStop.setStopType(StopType.PUBLIC);
        virtualStop.setLatitude(latitude);
        virtualStop.setLongitude(longitude);
        virtualStop.setRadiusMeters(DEFAULT_STOP_RADIUS_METERS);
        virtualStop.setActive(true);
        virtualStop.setTemporaryStop(true);
        virtualStop.setCreatedBy(user);
        virtualStop.setCompany(routeOffer.getCompany());
        virtualStop.setEvent(routeOffer.getEvent());
        return virtualStopRepository.save(virtualStop);
    }

    private String safeStopName(String requestedName, String fallback) {
        return requestedName == null || requestedName.isBlank() ? fallback : requestedName.trim();
    }

    private void applyRouteMatchToRideRequest(RideRequest rideRequest, RouteMatchResponseDTO routeMatch) {
        if (routeMatch == null) {
            return;
        }

        rideRequest.setRequestedPickupLatitude(routeMatch.getRequestedPickupLatitude());
        rideRequest.setRequestedPickupLongitude(routeMatch.getRequestedPickupLongitude());
        rideRequest.setRequestedDestinationLatitude(routeMatch.getRequestedDestinationLatitude());
        rideRequest.setRequestedDestinationLongitude(routeMatch.getRequestedDestinationLongitude());
        rideRequest.setPickupWalkMeters(routeMatch.getPickupWalkMeters());
        rideRequest.setDestinationWalkMeters(routeMatch.getDestinationWalkMeters());
        rideRequest.setPickupRouteOffsetMeters(routeMatch.getPickupRouteOffsetMeters());
        rideRequest.setDropoffRouteOffsetMeters(routeMatch.getDropoffRouteOffsetMeters());
        rideRequest.setMatchQuality(routeMatch.getMatchQuality());
        rideRequest.setMatchProvider(routeMatch.getPickupSnapProvider()
                + "+"
                + routeMatch.getDestinationSnapProvider()
                + "+ROUTE_POLYLINE");
    }

    private void validateStopPair(VirtualStop originStop, VirtualStop destinationStop) {
        if (originStop.getId() != null && originStop.getId().equals(destinationStop.getId())) {
            throw new BadRequestException("Origin and destination stops must be different");
        }
    }

    private void validateStopAccess(ContextType context,
                                    Optional<CompanyMembership> membership,
                                    VirtualStop stop,
                                    String label) {
        if (context == ContextType.COMPANY) {
            if (membership.isEmpty()) {
                throw new ForbiddenException("COMPANY_MEMBERSHIP_REQUIRED", "Company routes require an active company membership");
            }

            Long companyId = membership.get().getCompany().getId();
            boolean allowed = (stop.getCompany() != null && stop.getCompany().getId().equals(companyId))
                    || (stop.getEvent() != null
                    && stop.getEvent().getCompany() != null
                    && stop.getEvent().getCompany().getId().equals(companyId));

            if (!allowed) {
                throw new BadRequestException("Selected " + label + " stop is outside your company network");
            }
            return;
        }

        boolean allowed = stop.getCompany() == null
                && (stop.getEvent() == null || stop.getEvent().getContext() == ContextType.INDIVIDUAL);
        if (!allowed) {
            throw new BadRequestException("Selected " + label + " stop is not available in individual mode");
        }
    }

    private VirtualStop resolveRideRequestStop(Long requestedStopId,
                                               VirtualStop defaultStop,
                                               String label) {
        if (requestedStopId == null) {
            return defaultStop;
        }
        return findStop(requestedStopId, label);
    }

    private void validateRideRequestStops(RouteOffer routeOffer,
                                          Optional<CompanyMembership> membership,
                                          VirtualStop originStop,
                                          VirtualStop destinationStop) {
        validateStopPair(originStop, destinationStop);
        validateStopAccess(routeOffer.getContext(), membership, originStop, "origin");
        validateStopAccess(routeOffer.getContext(), membership, destinationStop, "destination");
    }

    private void ensureRouteGeometry(RouteOffer routeOffer) {
        if (routeOffer.getRouteEncodedPolyline() != null && !routeOffer.getRouteEncodedPolyline().isBlank()) {
            backfillRouteSteps(routeOffer);
            if (approvedStopsNeedRouteRefresh(routeOffer)) {
                refreshRouteGeometryWithApprovedStops(routeOffer, true);
            }
            return;
        }

        Optional<CompanyMembership> membership = routeOffer.getContext() == ContextType.COMPANY
                ? companyMembershipRepository.findFirstByUserIdAndActiveTrue(routeOffer.getDriver().getId())
                : Optional.empty();
        List<RouteCandidateResult> candidates = buildRouteCandidates(
                routeOffer.getContext(),
                membership,
                routeOffer.getOriginStop(),
                routeOffer.getDestinationStop()
        );
        if (candidates.isEmpty()) {
            applyRouteGeometry(
                    routeOffer,
                    routeGeometryService.computeRoute(routeOffer.getOriginStop(), routeOffer.getDestinationStop(), List.of())
            );
            routeOffer.setCoveredStopCount(0);
            routeOffer.setCoveredStopIdsJson(writeLongList(List.of()));
            routeOffer.setRouteCandidateSource(routeOffer.getRoutingProvider());
            routeOffer.setRouteCandidateWarning(null);
        } else {
            applyRouteCandidate(routeOffer, candidates.getFirst());
        }
        RouteOffer savedRouteOffer = routeOfferRepository.save(routeOffer);
        refreshRouteGeometryWithApprovedStops(savedRouteOffer, false);
    }

    private void applyRouteGeometry(RouteOffer routeOffer, RouteGeometryResult routeGeometry) {
        routeOffer.setRouteEncodedPolyline(routeGeometry.encodedPolyline());
        routeOffer.setRoutePathJson(writeRoutePath(routeGeometry.routePath()));
        routeOffer.setNoStopRangesJson(writeNoStopRanges(routeGeometry.noStopRanges()));
        routeOffer.setRouteStepsJson(writeRouteSteps(routeGeometry.steps()));
        routeOffer.setRouteDistanceMeters(routeGeometry.distanceMeters());
        routeOffer.setRouteDurationSeconds(routeGeometry.durationSeconds());
        routeOffer.setRoutingProvider(routeGeometry.provider());
        routeOffer.setRoutingComputedAt(LocalDateTime.now());
    }

    private void applyRouteCandidate(RouteOffer routeOffer, RouteCandidateResult candidate) {
        applyRouteGeometry(routeOffer, candidate.geometry());
        routeOffer.setCoveredStopCount(candidate.coveredStopCount());
        routeOffer.setCoveredStopIdsJson(writeLongList(candidate.coveredStopIds()));
        routeOffer.setRouteCandidateSource(candidate.geometry().provider());
        routeOffer.setRouteCandidateWarning(candidate.warning());
    }

    private RouteOffer refreshRouteGeometryWithApprovedStops(RouteOffer routeOffer, boolean recomputeWhenNoApprovedStops) {
        if (routeOffer.getId() == null) {
            return routeOffer;
        }

        // @EntityGraph'sız sorgu + DB seviyesinde APPROVED filtresi → createRouteOffer
        // route'u reuse edip aynı session'da query atınca oluşan Hibernate hydration NPE'sini önler.
        List<RideRequest> approvedRequests = rideRequestRepository
                .findAllByRouteOfferIdAndStatus(routeOffer.getId(), RideRequestStatus.APPROVED)
                .stream()
                .sorted(Comparator
                        .comparing((RideRequest request) -> nullableMeters(request.getPickupRouteOffsetMeters()))
                        .thenComparing(RideRequest::getCreatedAt, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();

        if (approvedRequests.isEmpty() && !recomputeWhenNoApprovedStops) {
            return routeOffer;
        }

        List<VirtualStop> waypoints = approvedRequests
                .stream()
                .map(RideRequest::getOriginStop)
                .filter(Objects::nonNull)
                .filter(stop -> !sameStop(stop, routeOffer.getOriginStop()))
                .filter(stop -> !sameStop(stop, routeOffer.getDestinationStop()))
                .collect(Collectors.collectingAndThen(
                        Collectors.toMap(
                                this::stopIdentity,
                                stop -> stop,
                                (existing, ignored) -> existing,
                                java.util.LinkedHashMap::new
                        ),
                        map -> new ArrayList<>(map.values())
                ));

        RouteGeometryResult routeGeometry = routeGeometryService.computeRoute(
                routeOffer.getOriginStop(),
                routeOffer.getDestinationStop(),
                waypoints
        );
        applyRouteGeometry(routeOffer, routeGeometry);

        if (!waypoints.isEmpty()) {
            routeOffer.setRouteCandidateSource(routeGeometry.provider() + "_APPROVED_WAYPOINTS");
            routeOffer.setRouteCandidateWarning(null);
        }

        refreshApprovedRequestRouteMetrics(approvedRequests, routeGeometry.routePath(), routeGeometry.noStopRanges());
        rideRequestRepository.saveAll(approvedRequests);
        return routeOfferRepository.save(routeOffer);
    }

    private boolean approvedStopsNeedRouteRefresh(RouteOffer routeOffer) {
        if (routeOffer.getId() == null) {
            return false;
        }

        List<RouteGeometryPointDTO> routePath = readRoutePath(routeOffer);
        if (routePath.size() < 2) {
            return true;
        }

        Integer routeDistanceMeters = routeOffer.getRouteDistanceMeters();
        List<NoStopRange> noStopRanges = readNoStopRanges(routeOffer);
        return rideRequestRepository.findAllByRouteOfferId(routeOffer.getId())
                .stream()
                .filter(request -> request.getStatus() == RideRequestStatus.APPROVED)
                .anyMatch(request -> {
                    if (routeDistanceMeters != null
                            && request.getPickupRouteOffsetMeters() != null
                            && request.getPickupRouteOffsetMeters() > routeDistanceMeters + 250) {
                        return true;
                    }
                    if (request.getOriginStop() == null) {
                        return false;
                    }
                    RoutePolylineMatch pickupMatch = RoutePolylineMatcher.findNearestAllowedPoint(
                            routePath,
                            request.getOriginStop().getLatitude(),
                            request.getOriginStop().getLongitude(),
                            noStopRanges
                    );
                    return RoutePolylineMatcher.distanceMeters(
                            request.getOriginStop().getLatitude(),
                            request.getOriginStop().getLongitude(),
                            pickupMatch.latitude(),
                            pickupMatch.longitude()
                    ) > 250;
                });
    }

    private void refreshApprovedRequestRouteMetrics(List<RideRequest> approvedRequests,
                                                    List<RouteGeometryPointDTO> routePath,
                                                    List<NoStopRange> noStopRanges) {
        if (routePath == null || routePath.size() < 2) {
            return;
        }

        for (RideRequest request : approvedRequests) {
            if (request.getOriginStop() != null) {
                RoutePolylineMatch pickupMatch = RoutePolylineMatcher.findNearestAllowedPoint(
                        routePath,
                        request.getOriginStop().getLatitude(),
                        request.getOriginStop().getLongitude(),
                        noStopRanges
                );
                request.setPickupRouteOffsetMeters(pickupMatch.offsetMeters());
                request.setPickupWalkMeters((int) Math.round(RoutePolylineMatcher.distanceMeters(
                        request.getRequestedPickupLatitude() == null
                                ? request.getOriginStop().getLatitude()
                                : request.getRequestedPickupLatitude(),
                        request.getRequestedPickupLongitude() == null
                                ? request.getOriginStop().getLongitude()
                                : request.getRequestedPickupLongitude(),
                        pickupMatch.latitude(),
                        pickupMatch.longitude()
                )));
            }

            if (request.getDestinationStop() != null) {
                RoutePolylineMatch dropoffMatch = RoutePolylineMatcher.findNearestAllowedPoint(
                        routePath,
                        request.getDestinationStop().getLatitude(),
                        request.getDestinationStop().getLongitude(),
                        noStopRanges
                );
                request.setDropoffRouteOffsetMeters(dropoffMatch.offsetMeters());
                request.setDestinationWalkMeters((int) Math.round(RoutePolylineMatcher.distanceMeters(
                        request.getRequestedDestinationLatitude() == null
                                ? request.getDestinationStop().getLatitude()
                                : request.getRequestedDestinationLatitude(),
                        request.getRequestedDestinationLongitude() == null
                                ? request.getDestinationStop().getLongitude()
                                : request.getRequestedDestinationLongitude(),
                        dropoffMatch.latitude(),
                        dropoffMatch.longitude()
                )));
            }
        }
    }

    private String stopIdentity(VirtualStop stop) {
        if (stop.getId() != null) {
            return "id:" + stop.getId();
        }
        return "coord:" + stop.getLatitude() + "," + stop.getLongitude();
    }

    private String writeRoutePath(List<RouteGeometryPointDTO> routePath) {
        try {
            return objectMapper.writeValueAsString(routePath);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Failed to persist Google route geometry", exception);
        }
    }

    private String writeLongList(List<Long> values) {
        try {
            return objectMapper.writeValueAsString(values == null ? List.of() : values);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Failed to persist route candidate metadata", exception);
        }
    }

    private List<RouteGeometryPointDTO> readRoutePath(RouteOffer routeOffer) {
        if (routeOffer.getRoutePathJson() == null || routeOffer.getRoutePathJson().isBlank()) {
            return List.of();
        }

        try {
            List<RouteGeometryPointDTO> routePath = objectMapper.readValue(routeOffer.getRoutePathJson(), ROUTE_PATH_TYPE);
            return routePath == null ? List.of() : routePath;
        } catch (Exception exception) {
            return List.of();
        }
    }

    private List<NoStopRange> readNoStopRanges(RouteOffer routeOffer) {
        // Adımlar saklıysa güncel kurallarla yeniden sınıflandır (kural değişikliği eski rotalara da uygulanır).
        List<RouteStep> steps = readRouteSteps(routeOffer);
        if (!steps.isEmpty()) {
            return RoadClassifier.ranges(steps, steps.getLast().endMeters());
        }
        if ("[]".equals(routeOffer.getRouteStepsJson())) {
            // Eski rota, adımları bulunamadı: yolun tipini bilmiyoruz → güvenli taraf, yalnızca ESHOT duraklarında dur.
            List<NoStopRange> legacy = new ArrayList<>(readLegacyNoStopRanges(routeOffer));
            legacy.add(new NoStopRange(0, routePathLengthMeters(readRoutePath(routeOffer)) + 1, NoStopRange.Kind.BUS_STOP_ONLY));
            return legacy;
        }
        return readLegacyNoStopRanges(routeOffer);
    }

    private static double routePathLengthMeters(List<RouteGeometryPointDTO> path) {
        double length = 0;
        for (int index = 0; index < path.size() - 1; index++) {
            length += RoutePolylineMatcher.distanceMeters(path.get(index).getLatitude(), path.get(index).getLongitude(),
                    path.get(index + 1).getLatitude(), path.get(index + 1).getLongitude());
        }
        return length;
    }

    private List<NoStopRange> readLegacyNoStopRanges(RouteOffer routeOffer) {
        if (routeOffer.getNoStopRangesJson() == null || routeOffer.getNoStopRangesJson().isBlank()) {
            return List.of();
        }
        try {
            List<NoStopRange> ranges = objectMapper.readValue(routeOffer.getNoStopRangesJson(), NO_STOP_RANGES_TYPE);
            return ranges == null ? List.of() : ranges;
        } catch (Exception exception) {
            return List.of();
        }
    }

    private static final TypeReference<List<RouteStep>> ROUTE_STEPS_TYPE = new TypeReference<>() {
    };

    private List<RouteStep> readRouteSteps(RouteOffer routeOffer) {
        if (routeOffer.getRouteStepsJson() == null || routeOffer.getRouteStepsJson().isBlank()) {
            return List.of();
        }
        try {
            List<RouteStep> steps = objectMapper.readValue(routeOffer.getRouteStepsJson(), ROUTE_STEPS_TYPE);
            return steps == null ? List.of() : steps;
        } catch (Exception exception) {
            return List.of();
        }
    }

    private String writeRouteSteps(List<RouteStep> steps) {
        try {
            return objectMapper.writeValueAsString(steps == null ? List.of() : steps);
        } catch (Exception exception) {
            return "[]";
        }
    }

    /**
     * Adımları saklanmadan önce oluşturulmuş (eski) Google rotası: aynı yolu Google'dan bir kez daha iste,
     * çizgi aynıysa yalnızca adımlarını al (rotanın kendisi değişmez). Bulunamazsa "[]" yazılır, tekrar denenmez.
     */
    private void backfillRouteSteps(RouteOffer routeOffer) {
        if (routeOffer.getRouteStepsJson() != null
                || routeOffer.getRoutingProvider() == null
                || !routeOffer.getRoutingProvider().startsWith("GOOGLE")
                || routeOffer.getOriginStop() == null
                || routeOffer.getDestinationStop() == null) {
            return;
        }
        List<RouteGeometryPointDTO> currentPath = readRoutePath(routeOffer);
        List<RouteStep> steps = List.of();
        try {
            for (RouteGeometryResult candidate : routeGeometryService.computeRouteCandidates(
                    routeOffer.getOriginStop(), routeOffer.getDestinationStop(), List.of())) {
                if (!candidate.steps().isEmpty() && RouteSimilarity.isSameRoute(currentPath, candidate.routePath())) {
                    steps = candidate.steps();
                    break;
                }
            }
        } catch (RuntimeException exception) {
            return; // ağ hatası: bir sonraki açılışta tekrar denenir
        }
        routeOffer.setRouteStepsJson(writeRouteSteps(steps));
        routeOfferRepository.save(routeOffer);
    }

    private String writeNoStopRanges(List<NoStopRange> ranges) {
        try {
            return objectMapper.writeValueAsString(ranges == null ? List.of() : ranges);
        } catch (Exception exception) {
            return "[]";
        }
    }

    private List<Long> readCoveredStopIds(RouteOffer routeOffer) {
        if (routeOffer.getCoveredStopIdsJson() == null || routeOffer.getCoveredStopIdsJson().isBlank()) {
            return List.of();
        }

        try {
            List<Long> values = objectMapper.readValue(routeOffer.getCoveredStopIdsJson(), LONG_LIST_TYPE);
            return values == null ? List.of() : values;
        } catch (Exception exception) {
            return List.of();
        }
    }

    private VirtualStopResponseDTO toStopResponse(VirtualStop stop) {
        VirtualStopResponseDTO dto = new VirtualStopResponseDTO();
        dto.setId(stop.getId());
        dto.setName(stop.getName());
        dto.setStopType(stop.getStopType().name());
        dto.setLatitude(stop.getLatitude());
        dto.setLongitude(stop.getLongitude());
        dto.setRadiusMeters(stop.getRadiusMeters());
        dto.setActive(stop.isActive());
        dto.setTemporaryStop(stop.isTemporaryStop());
        if (stop.getCompany() != null) {
            dto.setCompanyId(stop.getCompany().getId());
            dto.setCompanyName(stop.getCompany().getName());
        }
        if (stop.getEvent() != null) {
            dto.setEventId(stop.getEvent().getId());
            dto.setEventTitle(stop.getEvent().getTitle());
        }
        if (stop.getCreatedBy() != null) {
            dto.setCreatedByUserId(stop.getCreatedBy().getId());
        }
        return dto;
    }

    private RouteOfferResponseDTO toRouteResponse(RouteOffer routeOffer) {
        return toRouteResponse(routeOffer, null);
    }

    private RouteOfferResponseDTO toRouteResponse(RouteOffer routeOffer,
                                                  TripSession activeTrip) {
        RouteOfferResponseDTO dto = new RouteOfferResponseDTO();
        dto.setId(routeOffer.getId());
        dto.setDriverId(routeOffer.getDriver().getId());
        dto.setContext(routeOffer.getContext().name());
        dto.setDriverName(routeOffer.getDriver().getFullName());
        dto.setCompanyName(routeOffer.getCompany() != null ? routeOffer.getCompany().getName() : null);
        dto.setOriginStopId(routeOffer.getOriginStop().getId());
        dto.setOriginStopName(routeOffer.getOriginStop().getName());
        dto.setOriginLatitude(routeOffer.getOriginStop().getLatitude());
        dto.setOriginLongitude(routeOffer.getOriginStop().getLongitude());
        dto.setDestinationStopId(routeOffer.getDestinationStop().getId());
        dto.setDestinationStopName(routeOffer.getDestinationStop().getName());
        dto.setDestinationLatitude(routeOffer.getDestinationStop().getLatitude());
        dto.setDestinationLongitude(routeOffer.getDestinationStop().getLongitude());
        dto.setDepartureTime(routeOffer.getDepartureTime());
        dto.setAvailableSeats(routeOffer.getAvailableSeats());
        dto.setCompanyOnly(routeOffer.isCompanyOnly());
        dto.setRouteEncodedPolyline(routeOffer.getRouteEncodedPolyline());
        dto.setRoutePath(readRoutePath(routeOffer));
        dto.setRouteDistanceMeters(routeOffer.getRouteDistanceMeters());
        dto.setRouteDurationSeconds(routeOffer.getRouteDurationSeconds());
        dto.setRoutingProvider(routeOffer.getRoutingProvider());
        dto.setRoutingComputedAt(routeOffer.getRoutingComputedAt());
        dto.setCoveredStopCount(routeOffer.getCoveredStopCount());
        dto.setCoveredStopIds(readCoveredStopIds(routeOffer));
        dto.setRouteCandidateSource(routeOffer.getRouteCandidateSource());
        dto.setRouteCandidateWarning(routeOffer.getRouteCandidateWarning());
        dto.setActiveTripId(activeTrip != null ? activeTrip.getId() : null);
        dto.setActiveTripStatus(activeTrip != null ? activeTrip.getStatus().name() : null);
        dto.setActiveTripStartedAt(activeTrip != null ? activeTrip.getStartedAt() : null);
        dto.setActiveForPassengers(activeTrip != null && activeTrip.getStatus() == TripSessionStatus.STARTED);
        findDriverProfile(routeOffer.getDriver().getId()).ifPresent(driverProfile -> {
            dto.setDriverRewardPointBalance(driverProfile.getRewardPointBalance());
            dto.setRewardPointsPerPassenger(driverProfile.getRewardPointsPerPassenger());
            dto.setEstimatedRewardPoints(driverProfile.getRewardPointsPerPassenger());
        });
        dto.setNotes(routeOffer.getNotes());
        return dto;
    }

    private RouteCandidateResponseDTO toRouteCandidateResponse(RouteCandidateResult candidate) {
        RouteCandidateResponseDTO dto = new RouteCandidateResponseDTO();
        dto.setCandidateKey(candidate.candidateKey());
        dto.setLabel(candidate.label());
        dto.setRouteEncodedPolyline(candidate.geometry().encodedPolyline());
        dto.setRoutePath(candidate.geometry().routePath());
        dto.setDistanceMeters(candidate.geometry().distanceMeters());
        dto.setDurationSeconds(candidate.geometry().durationSeconds());
        dto.setSource(candidate.geometry().provider());
        dto.setCoveredStopCount(candidate.coveredStopCount());
        dto.setCoveredStopIds(candidate.coveredStopIds());
        dto.setCoveredStopNames(candidate.coveredStopNames());
        dto.setWarning(candidate.warning());
        dto.setRecommended(candidate.recommended());
        return dto;
    }

    private TripSessionResponseDTO toTripSessionResponse(TripSession tripSession) {
        RouteOffer routeOffer = tripSession.getRouteOffer();
        TripSessionResponseDTO dto = new TripSessionResponseDTO();
        dto.setId(tripSession.getId());
        dto.setRouteOfferId(routeOffer.getId());
        dto.setDriverId(tripSession.getDriver().getId());
        dto.setDriverName(tripSession.getDriver().getFullName());
        dto.setStatus(tripSession.getStatus().name());
        dto.setStartedAt(tripSession.getStartedAt());
        dto.setEndedAt(tripSession.getEndedAt());
        dto.setContext(routeOffer.getContext().name());
        dto.setOriginStopId(routeOffer.getOriginStop().getId());
        dto.setOriginStopName(routeOffer.getOriginStop().getName());
        dto.setOriginLatitude(routeOffer.getOriginStop().getLatitude());
        dto.setOriginLongitude(routeOffer.getOriginStop().getLongitude());
        dto.setDestinationStopId(routeOffer.getDestinationStop().getId());
        dto.setDestinationStopName(routeOffer.getDestinationStop().getName());
        dto.setDestinationLatitude(routeOffer.getDestinationStop().getLatitude());
        dto.setDestinationLongitude(routeOffer.getDestinationStop().getLongitude());
        dto.setRouteEncodedPolyline(routeOffer.getRouteEncodedPolyline());
        dto.setRoutePath(readRoutePath(routeOffer));
        dto.setRouteDistanceMeters(routeOffer.getRouteDistanceMeters());
        dto.setRouteDurationSeconds(routeOffer.getRouteDurationSeconds());
        dto.setRoutingProvider(routeOffer.getRoutingProvider());
        findDriverProfile(routeOffer.getDriver().getId()).ifPresent(driverProfile -> {
            dto.setDriverRewardPointBalance(driverProfile.getRewardPointBalance());
            dto.setRewardPointsPerPassenger(driverProfile.getRewardPointsPerPassenger());
        });
        return dto;
    }

    private RoutePreviewResponseDTO toRoutePreviewResponse(ContextType context,
                                                           VirtualStop originStop,
                                                           VirtualStop destinationStop,
                                                           RouteGeometryResult routeGeometry) {
        RoutePreviewResponseDTO dto = new RoutePreviewResponseDTO();
        dto.setContext(context.name());
        dto.setOriginStopId(originStop.getId());
        dto.setOriginStopName(originStop.getName());
        dto.setOriginLatitude(originStop.getLatitude());
        dto.setOriginLongitude(originStop.getLongitude());
        dto.setDestinationStopId(destinationStop.getId());
        dto.setDestinationStopName(destinationStop.getName());
        dto.setDestinationLatitude(destinationStop.getLatitude());
        dto.setDestinationLongitude(destinationStop.getLongitude());
        dto.setRouteEncodedPolyline(routeGeometry.encodedPolyline());
        dto.setRoutePath(routeGeometry.routePath());
        dto.setRouteDistanceMeters(routeGeometry.distanceMeters());
        dto.setRouteDurationSeconds(routeGeometry.durationSeconds());
        dto.setRoutingProvider(routeGeometry.provider());
        return dto;
    }

    /** Bakan kişi yolcuysa ve talep onaylıysa PIN'i ekler (sürücü PIN'i asla görmez). */
    private RideRequestResponseDTO toRideRequestResponse(RideRequest rideRequest, User viewer) {
        RideRequestResponseDTO dto = toRideRequestResponse(rideRequest);
        boolean pinFlow = featureOn("boarding-pin");
        dto.setBoardingPinRequired(pinFlow);
        if (pinFlow
                && viewer != null
                && rideRequest.getPassenger().getId().equals(viewer.getId())
                && rideRequest.getStatus() == RideRequestStatus.APPROVED
                && rideRequest.getPassengerBoardedAt() == null) {
            dto.setBoardingPin(rideRequest.getBoardingPin());
        }
        return dto;
    }

    private RideRequestResponseDTO toRideRequestResponse(RideRequest rideRequest) {
        RouteOffer routeOffer = rideRequest.getRouteOffer();
        RideRequestResponseDTO dto = new RideRequestResponseDTO();
        dto.setId(rideRequest.getId());
        dto.setRouteOfferId(routeOffer.getId());
        dto.setRouteContext(routeOffer.getContext().name());
        dto.setRouteDepartureTime(routeOffer.getDepartureTime());
        dto.setCompanyName(routeOffer.getCompany() != null ? routeOffer.getCompany().getName() : null);
        dto.setDriverId(routeOffer.getDriver().getId());
        dto.setPassengerId(rideRequest.getPassenger().getId());
        dto.setPassengerName(rideRequest.getPassenger().getFullName());
        dto.setStatus(rideRequest.getStatus().name());
        dto.setPassengerBoarded(rideRequest.getPassengerBoardedAt() != null);
        if (EnumSet.of(RideRequestStatus.PENDING, RideRequestStatus.APPROVED).contains(rideRequest.getStatus())) {
            tripSessionRepository
                    .findFirstByRouteOffer_IdAndStatusOrderByStartedAtDesc(routeOffer.getId(), TripSessionStatus.STARTED)
                    .ifPresent(trip -> dto.setActiveTripId(trip.getId()));
        }
        dto.setDriverName(routeOffer.getDriver().getFullName());
        findDriverProfile(routeOffer.getDriver().getId())
                .map(DriverProfile::getVehicleProfile)
                .ifPresent(vehicle -> {
                    dto.setDriverPlateNumber(vehicle.getPlateNumber());
                    dto.setDriverVehicleType(vehicle.getVehicleType());
                    dto.setDriverVehicleBrandModel(vehicle.getBrandModel());
                    dto.setDriverVehicleColor(vehicle.getColor());
                });
        dto.setOriginStopId(rideRequest.getOriginStop().getId());
        dto.setOriginStopName(rideRequest.getOriginStop().getName());
        dto.setOriginLatitude(rideRequest.getOriginStop().getLatitude());
        dto.setOriginLongitude(rideRequest.getOriginStop().getLongitude());
        dto.setDestinationStopId(rideRequest.getDestinationStop().getId());
        dto.setDestinationStopName(rideRequest.getDestinationStop().getName());
        dto.setDestinationLatitude(rideRequest.getDestinationStop().getLatitude());
        dto.setDestinationLongitude(rideRequest.getDestinationStop().getLongitude());
        dto.setRouteOriginStopId(routeOffer.getOriginStop().getId());
        dto.setRouteOriginStopName(routeOffer.getOriginStop().getName());
        dto.setRouteOriginLatitude(routeOffer.getOriginStop().getLatitude());
        dto.setRouteOriginLongitude(routeOffer.getOriginStop().getLongitude());
        dto.setRouteDestinationStopId(routeOffer.getDestinationStop().getId());
        dto.setRouteDestinationStopName(routeOffer.getDestinationStop().getName());
        dto.setRouteDestinationLatitude(routeOffer.getDestinationStop().getLatitude());
        dto.setRouteDestinationLongitude(routeOffer.getDestinationStop().getLongitude());
        dto.setRequestedSeats(rideRequest.getRequestedSeats());
        dto.setRequestedPickupLatitude(rideRequest.getRequestedPickupLatitude());
        dto.setRequestedPickupLongitude(rideRequest.getRequestedPickupLongitude());
        dto.setRequestedDestinationLatitude(rideRequest.getRequestedDestinationLatitude());
        dto.setRequestedDestinationLongitude(rideRequest.getRequestedDestinationLongitude());
        dto.setPickupWalkMeters(rideRequest.getPickupWalkMeters());
        dto.setDestinationWalkMeters(rideRequest.getDestinationWalkMeters());
        dto.setPickupRouteOffsetMeters(rideRequest.getPickupRouteOffsetMeters());
        dto.setDropoffRouteOffsetMeters(rideRequest.getDropoffRouteOffsetMeters());
        dto.setMatchQuality(rideRequest.getMatchQuality());
        dto.setMatchProvider(rideRequest.getMatchProvider());
        dto.setCreatedAt(rideRequest.getCreatedAt());
        return dto;
    }

    private String capitalize(String value) {
        if (value == null || value.isBlank()) {
            return value;
        }
        return value.substring(0, 1).toUpperCase(Locale.ROOT) + value.substring(1);
    }

    /** Verilen kullanicilardan sürücü profili ONAYLI olanlarin ID'leri. */
    private java.util.Set<Long> approvedDriverUserIds(java.util.Collection<Long> driverUserIds) {
        if (driverUserIds.isEmpty()) {
            return java.util.Set.of();
        }
        return driverProfileRepository.findAllByUser_IdIn(driverUserIds).stream()
                .filter(profile -> profile.getStatus() == DriverApplicationStatus.APPROVED)
                .map(profile -> profile.getUser().getId())
                .collect(Collectors.toSet());
    }

    private List<RouteOffer> onlyApprovedDrivers(List<RouteOffer> routes) {
        java.util.Set<Long> approved = approvedDriverUserIds(routes.stream()
                .map(route -> route.getDriver().getId())
                .collect(Collectors.toSet()));
        return routes.stream()
                .filter(route -> approved.contains(route.getDriver().getId()))
                .collect(Collectors.toList());
    }

    private Optional<DriverProfile> findDriverProfile(Long userId) {
        return Optional.ofNullable(driverProfileRepository.findByUserId(userId))
                .flatMap(optional -> optional);
    }

    private record RouteMatchCandidate(RouteOffer route,
                                       TripSession activeTrip) {
    }
}
