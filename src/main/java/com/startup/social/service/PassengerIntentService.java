package com.startup.social.service;

import com.startup.social.exception.BadRequestException;
import com.startup.social.exception.NotFoundException;
import com.startup.social.exception.ForbiddenException;
import com.startup.social.exception.ConflictException;

import com.startup.social.dto.PassengerIntentNotificationDTO;
import com.startup.social.dto.PassengerIntentRequestDTO;
import com.startup.social.dto.PassengerIntentResponseDTO;
import com.startup.social.dto.RouteGeometryPointDTO;
import com.startup.social.entity.ContextType;
import com.startup.social.entity.PassengerIntent;
import com.startup.social.entity.PassengerIntentStatus;
import com.startup.social.entity.RouteOffer;
import com.startup.social.entity.TripSession;
import com.startup.social.entity.TripSessionStatus;
import com.startup.social.entity.User;
import com.startup.social.repository.PassengerIntentRepository;
import com.startup.social.repository.TripSessionRepository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Service
public class PassengerIntentService {

    // Snap threshold: biniş/iniş noktası rotanın bu mesafe içindeyse eşleşir
    private static final int INTENT_MATCH_RADIUS_METERS = 2_000;
    // Sürücü rota seçim ekranı: kandidatın kaç intent kapsadığını hesapla
    private static final int CANDIDATE_INTENT_RADIUS_METERS = 3_000;

    private final PassengerIntentRepository intentRepository;
    private final TripSessionRepository tripSessionRepository;
    private final SimpMessagingTemplate messagingTemplate;
    private final ObjectMapper objectMapper;
    private final IntentNotificationScope notificationScope;

    public PassengerIntentService(PassengerIntentRepository intentRepository,
                                  TripSessionRepository tripSessionRepository,
                                  SimpMessagingTemplate messagingTemplate,
                                  ObjectMapper objectMapper,
                                  IntentNotificationScope notificationScope) {
        this.intentRepository = intentRepository;
        this.tripSessionRepository = tripSessionRepository;
        this.messagingTemplate = messagingTemplate;
        this.objectMapper = objectMapper;
        this.notificationScope = notificationScope;
    }

    /**
     * Yolcu biniş/iniş koordinatlarını kaydeder, o anda aktif sürüşü olan
     * yakın sürücülere WebSocket ile yoğunluk bildirimi gönderir.
     */
    @Transactional
    public PassengerIntentResponseDTO createIntent(User passenger, PassengerIntentRequestDTO req) {
        if (req.getPickupLatitude() == null || req.getPickupLongitude() == null
                || req.getDropoffLatitude() == null || req.getDropoffLongitude() == null) {
            throw new BadRequestException("Biniş ve iniş koordinatları zorunludur");
        }

        // Mevcut açık niyeti iptal et (yolcu başına tek aktif niyet)
        intentRepository.findFirstByPassenger_IdAndStatusOrderByCreatedAtDesc(
                passenger.getId(), PassengerIntentStatus.OPEN)
                .ifPresent(old -> {
                    old.setStatus(PassengerIntentStatus.CANCELLED);
                    intentRepository.save(old);
                });

        ContextType context = "COMPANY".equalsIgnoreCase(req.getContext())
                ? ContextType.COMPANY : ContextType.INDIVIDUAL;

        PassengerIntent intent = new PassengerIntent();
        intent.setPassenger(passenger);
        intent.setPickupLatitude(req.getPickupLatitude());
        intent.setPickupLongitude(req.getPickupLongitude());
        intent.setDropoffLatitude(req.getDropoffLatitude());
        intent.setDropoffLongitude(req.getDropoffLongitude());
        intent.setContext(context);
        PassengerIntent saved = intentRepository.save(intent);

        // Aktif sürüşü olan yakın sürücülere push
        pushIntentToNearbyActiveDrivers(passenger, saved);

        return toResponse(saved);
    }

    /**
     * Yolcunun mevcut açık niyetini döner.
     */
    @Transactional(readOnly = true)
    public Optional<PassengerIntentResponseDTO> getMyOpenIntent(User passenger) {
        return intentRepository.findFirstByPassenger_IdAndStatusOrderByCreatedAtDesc(
                        passenger.getId(), PassengerIntentStatus.OPEN)
                .map(this::toResponse);
    }

    /**
     * Niyeti iptal eder.
     */
    @Transactional
    public void cancelIntent(User passenger, Long intentId) {
        PassengerIntent intent = intentRepository.findById(intentId)
                .orElseThrow(() -> new NotFoundException("Niyet bulunamadı: " + intentId));
        if (!intent.getPassenger().getId().equals(passenger.getId())) {
            throw new ForbiddenException("Bu niyet size ait değil");
        }
        intent.setStatus(PassengerIntentStatus.CANCELLED);
        intentRepository.save(intent);
    }

    /**
     * Sürücü bir niyeti kabul etmek istediğinde: niyeti ve sürücünün aktif rotasını
     * doğrular, RideRequest oluşturmak için gereken veriyi döner. RideRequest üretimi
     * controller'da RideRequests ile yapılır (rota ve sefer modülleri zaten bu servise
     * bağımlı olduğundan döngüye girmemek için burada üretmiyoruz).
     */
    @Transactional(readOnly = true)
    public AcceptancePlan planDriverAcceptance(User driver, Long intentId) {
        PassengerIntent intent = intentRepository.findById(intentId)
                .orElseThrow(() -> new NotFoundException("Niyet bulunamadı: " + intentId));
        if (intent.getStatus() == PassengerIntentStatus.CANCELLED
                || intent.getStatus() == PassengerIntentStatus.EXPIRED) {
            throw new ConflictException("Bu niyet artık aktif değil");
        }
        TripSession active = tripSessionRepository
                .findFirstByDriver_IdAndStatusOrderByStartedAtDesc(driver.getId(), TripSessionStatus.STARTED)
                .orElseThrow(() -> new ConflictException("NO_ACTIVE_TRIP", "Aktif sürüşünüz yok"));
        RouteOffer route = active.getRouteOffer();
        if (route == null) {
            throw new ConflictException("NO_ACTIVE_TRIP", "Aktif rota bulunamadı");
        }
        return new AcceptancePlan(
                intent.getPassenger(), route.getId(),
                intent.getPickupLatitude(), intent.getPickupLongitude(),
                intent.getDropoffLatitude(), intent.getDropoffLongitude());
    }

    /** Niyeti ACCEPTED işaretler (RideRequest başarıyla oluşturulup onaylandıktan sonra). */
    @Transactional
    public void markAccepted(Long intentId, Long routeOfferId) {
        intentRepository.findById(intentId).ifPresent(intent -> {
            intent.setStatus(PassengerIntentStatus.ACCEPTED);
            intent.setMatchedRouteOfferId(routeOfferId);
            intentRepository.save(intent);
        });
    }

    /** Sürücü kabulü için gereken veri (passenger + aktif rota + ham koordinatlar). */
    public record AcceptancePlan(
            User passenger, Long routeOfferId,
            double pickupLatitude, double pickupLongitude,
            double dropoffLatitude, double dropoffLongitude) {}

    /**
     * Sürücü sürüş başlattığında çağrılır.
     * Havuzdaki OPEN niyetleri rota ile karşılaştırır; uyanlara snap uygular.
     * Sürücüye eşleşen niyet sayısını ve detaylarını WebSocket ile push eder.
     */
    @Transactional
    public void matchIntentsOnTripStart(TripSession session) {
        RouteOffer route = session.getRouteOffer();
        if (route == null || route.getDriver() == null) return;

        List<PassengerIntent> openIntents = intentRepository
                .findAllByStatusAndContextAndExpiresAtAfter(
                        PassengerIntentStatus.OPEN, route.getContext(), LocalDateTime.now());

        Optional<String> driverTopic = notificationScope.topicForRouteDriver(route);

        for (PassengerIntent intent : openIntents) {
            // Kurumsal niyet yalnizca ayni sirketin sürücüsüyle eslesir
            if (!notificationScope.passengerMayReach(intent.getPassenger(), intent.getContext(), route)) continue;

            IntentRouteMatch match = evaluateMatch(intent, route);
            if (!match.qualifies()) continue;

            // Snap uygula
            intent.setSnappedPickupLatitude(match.snappedPickupLat());
            intent.setSnappedPickupLongitude(match.snappedPickupLng());
            intent.setSnappedDropoffLatitude(match.snappedDropoffLat());
            intent.setSnappedDropoffLongitude(match.snappedDropoffLng());
            intent.setMatchedRouteOfferId(route.getId());
            intent.setStatus(PassengerIntentStatus.MATCHED);
            intentRepository.save(intent);

            // Sürücüye push
            PassengerIntentNotificationDTO notification = new PassengerIntentNotificationDTO();
            notification.setIntentId(intent.getId());
            notification.setPassengerId(intent.getPassenger().getId());
            notification.setPassengerName(intent.getPassenger().getFullName());
            notification.setVirtualStopId(null);
            notification.setStopName("Snap: " + fmt(match.snappedPickupLat(), match.snappedPickupLng()));
            notification.setStopLatitude(match.snappedPickupLat());
            notification.setStopLongitude(match.snappedPickupLng());
            notification.setRouteOfferId(route.getId());
            notification.setRouteOriginName(route.getOriginStop() != null ? route.getOriginStop().getName() : "");
            notification.setRouteDestinationName(route.getDestinationStop() != null ? route.getDestinationStop().getName() : "");
            notification.setDistanceMeters(match.pickupDistanceMeters());

            driverTopic.ifPresent(topic -> messagingTemplate.convertAndSend(topic, notification));
        }
    }

    /**
     * Kandidat rotalar için yakındaki niyet sayısını hesaplar.
     * Sürücü rota seçim ekranında her kart için gösterilir.
     */
    @Transactional(readOnly = true)
    public int countNearbyIntents(ContextType context,
                                  List<RouteGeometryPointDTO> routePath,
                                  double originLat, double originLng,
                                  double destLat, double destLng) {
        List<PassengerIntent> openIntents = intentRepository
                .findAllByStatusAndContextAndExpiresAtAfter(
                        PassengerIntentStatus.OPEN, context, LocalDateTime.now());

        int count = 0;
        for (PassengerIntent intent : openIntents) {
            int pickupDist = nearestDistanceToPath(
                    intent.getPickupLatitude(), intent.getPickupLongitude(),
                    routePath, originLat, originLng, destLat, destLng);
            int dropoffDist = nearestDistanceToPath(
                    intent.getDropoffLatitude(), intent.getDropoffLongitude(),
                    routePath, originLat, originLng, destLat, destLng);
            if (pickupDist <= CANDIDATE_INTENT_RADIUS_METERS
                    && dropoffDist <= CANDIDATE_INTENT_RADIUS_METERS) {
                count++;
            }
        }
        return count;
    }

    // ── Private helpers ──────────────────────────────────────────────────────

    private void pushIntentToNearbyActiveDrivers(User passenger, PassengerIntent intent) {
        List<TripSession> activeSessions = tripSessionRepository
                .findAllByStatusOrderByStartedAtDesc(TripSessionStatus.STARTED);

        for (TripSession session : activeSessions) {
            RouteOffer route = session.getRouteOffer();
            if (route == null || route.getDriver() == null) continue;
            if (!notificationScope.passengerMayReach(passenger, intent.getContext(), route)) continue;

            IntentRouteMatch match = evaluateMatch(intent, route);
            if (!match.qualifies()) continue;

            PassengerIntentNotificationDTO notification = new PassengerIntentNotificationDTO();
            notification.setIntentId(intent.getId());
            notification.setPassengerId(passenger.getId());
            notification.setPassengerName(passenger.getFullName());
            notification.setVirtualStopId(null);
            notification.setStopName(fmt(intent.getPickupLatitude(), intent.getPickupLongitude()));
            notification.setStopLatitude(intent.getPickupLatitude());
            notification.setStopLongitude(intent.getPickupLongitude());
            notification.setRouteOfferId(route.getId());
            notification.setRouteOriginName(route.getOriginStop() != null ? route.getOriginStop().getName() : "");
            notification.setRouteDestinationName(route.getDestinationStop() != null ? route.getDestinationStop().getName() : "");
            notification.setDistanceMeters(match.pickupDistanceMeters());

            notificationScope.topicForRouteDriver(route)
                    .ifPresent(topic -> messagingTemplate.convertAndSend(topic, notification));
        }
    }

    private IntentRouteMatch evaluateMatch(PassengerIntent intent, RouteOffer route) {
        List<RouteGeometryPointDTO> path = parseRoutePath(route);

        double originLat = route.getOriginStop() != null ? route.getOriginStop().getLatitude() : 0;
        double originLng = route.getOriginStop() != null ? route.getOriginStop().getLongitude() : 0;
        double destLat = route.getDestinationStop() != null ? route.getDestinationStop().getLatitude() : 0;
        double destLng = route.getDestinationStop() != null ? route.getDestinationStop().getLongitude() : 0;

        int pickupDist = nearestDistanceToPath(
                intent.getPickupLatitude(), intent.getPickupLongitude(),
                path, originLat, originLng, destLat, destLng);
        int dropoffDist = nearestDistanceToPath(
                intent.getDropoffLatitude(), intent.getDropoffLongitude(),
                path, originLat, originLng, destLat, destLng);

        if (pickupDist > INTENT_MATCH_RADIUS_METERS || dropoffDist > INTENT_MATCH_RADIUS_METERS) {
            return IntentRouteMatch.noMatch();
        }

        // Snap: rota üzerindeki en yakın noktayı bul
        double[] snappedPickup = nearestPointOnPath(intent.getPickupLatitude(), intent.getPickupLongitude(), path, originLat, originLng, destLat, destLng);
        double[] snappedDropoff = nearestPointOnPath(intent.getDropoffLatitude(), intent.getDropoffLongitude(), path, originLat, originLng, destLat, destLng);

        return new IntentRouteMatch(true, snappedPickup[0], snappedPickup[1],
                snappedDropoff[0], snappedDropoff[1], pickupDist);
    }

    private int nearestDistanceToPath(double lat, double lng,
                                       List<RouteGeometryPointDTO> path,
                                       double originLat, double originLng,
                                       double destLat, double destLng) {
        int best = Math.min(
                haversineMeters(lat, lng, originLat, originLng),
                haversineMeters(lat, lng, destLat, destLng));
        for (RouteGeometryPointDTO pt : path) {
            best = Math.min(best, haversineMeters(lat, lng, pt.getLatitude(), pt.getLongitude()));
        }
        return best;
    }

    private double[] nearestPointOnPath(double lat, double lng,
                                         List<RouteGeometryPointDTO> path,
                                         double originLat, double originLng,
                                         double destLat, double destLng) {
        double bestLat = originLat, bestLng = originLng;
        int bestDist = haversineMeters(lat, lng, originLat, originLng);

        int d = haversineMeters(lat, lng, destLat, destLng);
        if (d < bestDist) { bestDist = d; bestLat = destLat; bestLng = destLng; }

        for (RouteGeometryPointDTO pt : path) {
            d = haversineMeters(lat, lng, pt.getLatitude(), pt.getLongitude());
            if (d < bestDist) { bestDist = d; bestLat = pt.getLatitude(); bestLng = pt.getLongitude(); }
        }
        return new double[]{bestLat, bestLng};
    }

    private List<RouteGeometryPointDTO> parseRoutePath(RouteOffer route) {
        if (route.getRoutePathJson() == null) return List.of();
        try {
            return objectMapper.readValue(route.getRoutePathJson(),
                    new TypeReference<List<RouteGeometryPointDTO>>() {});
        } catch (Exception e) {
            return List.of();
        }
    }

    private static int haversineMeters(double lat1, double lng1, double lat2, double lng2) {
        final double R = 6_371_000;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return (int) (R * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a)));
    }

    private static String fmt(double lat, double lng) {
        return String.format("%.4f, %.4f", lat, lng);
    }

    private PassengerIntentResponseDTO toResponse(PassengerIntent intent) {
        PassengerIntentResponseDTO dto = new PassengerIntentResponseDTO();
        dto.setId(intent.getId());
        dto.setPickupLatitude(intent.getPickupLatitude());
        dto.setPickupLongitude(intent.getPickupLongitude());
        dto.setDropoffLatitude(intent.getDropoffLatitude());
        dto.setDropoffLongitude(intent.getDropoffLongitude());
        dto.setSnappedPickupLatitude(intent.getSnappedPickupLatitude());
        dto.setSnappedPickupLongitude(intent.getSnappedPickupLongitude());
        dto.setSnappedDropoffLatitude(intent.getSnappedDropoffLatitude());
        dto.setSnappedDropoffLongitude(intent.getSnappedDropoffLongitude());
        dto.setMatchedRouteOfferId(intent.getMatchedRouteOfferId());
        dto.setStatus(intent.getStatus().name());
        dto.setContext(intent.getContext().name());
        dto.setCreatedAt(intent.getCreatedAt());
        dto.setExpiresAt(intent.getExpiresAt());
        return dto;
    }

    private record IntentRouteMatch(
            boolean qualifies,
            double snappedPickupLat, double snappedPickupLng,
            double snappedDropoffLat, double snappedDropoffLng,
            int pickupDistanceMeters) {

        static IntentRouteMatch noMatch() {
            return new IntentRouteMatch(false, 0, 0, 0, 0, Integer.MAX_VALUE);
        }
    }
}
