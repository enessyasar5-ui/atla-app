package com.startup.social.transport.waiting;

import com.startup.social.transport.pairing.Pairing;
import com.startup.social.dto.PassengerIntentNotificationDTO;
import com.startup.social.dto.PassengerIntentRequestDTO;
import com.startup.social.dto.PassengerIntentResponseDTO;
import com.startup.social.dto.RouteGeometryPointDTO;
import com.startup.social.entity.CompanyMembership;
import com.startup.social.entity.ContextType;
import com.startup.social.entity.PassengerIntent;
import com.startup.social.entity.PassengerIntentStatus;
import com.startup.social.entity.RouteOffer;
import com.startup.social.entity.TripSession;
import com.startup.social.entity.TripSessionStatus;
import com.startup.social.entity.User;
import com.startup.social.exception.BadRequestException;
import com.startup.social.exception.ConflictException;
import com.startup.social.exception.ForbiddenException;
import com.startup.social.exception.NotFoundException;
import com.startup.social.repository.PassengerIntentRepository;
import com.startup.social.repository.TripSessionRepository;
import com.startup.social.transport.shared.People;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

@Service
class WaitingService implements WaitingPassengers {

    private static final int NEAR_ROUTE_METERS = 2_000;
    /** Sürücü henüz yol seçerken biraz daha geniş bakılır. */
    private static final int NEAR_CANDIDATE_METERS = 3_000;
    private static final Set<PassengerIntentStatus> WAITING = Set.of(PassengerIntentStatus.OPEN, PassengerIntentStatus.MATCHED);
    private static final TypeReference<List<RouteGeometryPointDTO>> PATH_TYPE = new TypeReference<>() {
    };

    private final PassengerIntentRepository intents;
    private final TripSessionRepository trips;
    private final People people;
    private final Pairing pairing;
    private final SimpMessagingTemplate messages;
    private final ObjectMapper json;

    WaitingService(PassengerIntentRepository intents, TripSessionRepository trips, People people, Pairing pairing,
                   SimpMessagingTemplate messages, ObjectMapper json) {
        this.intents = intents;
        this.trips = trips;
        this.people = people;
        this.pairing = pairing;
        this.messages = messages;
        this.json = json;
    }

    @Override
    @Transactional
    public PassengerIntentResponseDTO ask(User passenger, PassengerIntentRequestDTO request) {
        if (request.getPickupLatitude() == null || request.getPickupLongitude() == null
                || request.getDropoffLatitude() == null || request.getDropoffLongitude() == null) {
            throw new BadRequestException("Biniş ve iniş koordinatları zorunludur");
        }
        intents.findAllByPassenger_IdAndStatusIn(passenger.getId(), WAITING)
                .forEach(old -> old.setStatus(PassengerIntentStatus.CANCELLED));

        PassengerIntent intent = new PassengerIntent();
        intent.setPassenger(passenger);
        intent.setPickupLatitude(request.getPickupLatitude());
        intent.setPickupLongitude(request.getPickupLongitude());
        intent.setDropoffLatitude(request.getDropoffLatitude());
        intent.setDropoffLongitude(request.getDropoffLongitude());
        intent.setContext("COMPANY".equalsIgnoreCase(request.getContext()) ? ContextType.COMPANY : ContextType.INDIVIDUAL);
        PassengerIntent saved = intents.save(intent);

        boolean someoneElse = someoneElsePasses(saved);
        for (TripSession trip : trips.findAllByStatusOrderByStartedAtDesc(TripSessionStatus.STARTED)) {
            RouteOffer route = trip.getRouteOffer();
            if (reachable(passenger, saved.getContext(), route, someoneElse)) {
                fit(saved, path(route), NEAR_ROUTE_METERS).ifPresent(fit -> tellDriver(saved, route, fit));
            }
        }
        return toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PassengerIntentResponseDTO> mine(User passenger) {
        return intents.findAllByPassenger_IdAndStatusIn(passenger.getId(), WAITING).stream()
                .filter(WaitingService::stillWaiting)
                .findFirst()
                .map(this::toResponse);
    }

    @Override
    @Transactional
    public void cancel(User passenger, Long id) {
        PassengerIntent intent = lock(id);
        if (!intent.getPassenger().getId().equals(passenger.getId())) {
            throw new ForbiddenException("Bu niyet size ait değil");
        }
        if (intent.getStatus() == PassengerIntentStatus.ACCEPTED) {
            throw new ConflictException("ALREADY_ACCEPTED", "Bir sürücü seni aldı; yolculuğu iptal edebilirsin");
        }
        intent.setStatus(PassengerIntentStatus.CANCELLED);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Claim claim(User driver, Long id) {
        PassengerIntent intent = lock(id);
        if (!stillWaiting(intent)) {
            throw new ConflictException("NOT_WAITING", "Bu yolcu artık beklemiyor");
        }
        Long routeOfferId = trips.findFirstByDriver_IdAndStatusOrderByStartedAtDesc(driver.getId(), TripSessionStatus.STARTED)
                .orElseThrow(() -> new ConflictException("NO_ACTIVE_TRIP", "Aktif sürüşünüz yok"))
                .getRouteOffer().getId();
        intent.setStatus(PassengerIntentStatus.ACCEPTED);
        intent.setMatchedRouteOfferId(routeOfferId);
        return new Claim(intent.getPassenger(), routeOfferId, intent.getPickupLatitude(), intent.getPickupLongitude(),
                intent.getDropoffLatitude(), intent.getDropoffLongitude());
    }

    @Override
    @Transactional
    public void tripStarted(TripSession trip) {
        RouteOffer route = trip.getRouteOffer();
        List<RouteGeometryPointDTO> path = path(route);
        for (PassengerIntent intent : open(route.getContext())) {
            if (!reachable(intent.getPassenger(), intent.getContext(), route, false)
                    || (!reachable(intent.getPassenger(), intent.getContext(), route, true) && someoneElsePasses(intent))) {
                continue;
            }
            fit(intent, path, NEAR_ROUTE_METERS).ifPresent(fit -> {
                intent.setSnappedPickupLatitude(fit.pickup().latitude());
                intent.setSnappedPickupLongitude(fit.pickup().longitude());
                intent.setSnappedDropoffLatitude(fit.dropoff().latitude());
                intent.setSnappedDropoffLongitude(fit.dropoff().longitude());
                intent.setMatchedRouteOfferId(route.getId());
                intent.setStatus(PassengerIntentStatus.MATCHED);
                tellDriver(intent, route, fit);
            });
        }
    }

    @Override
    @Transactional(readOnly = true)
    public int countAlong(ContextType context, List<RouteGeometryPointDTO> path) {
        return (int) open(context).stream().filter(intent -> fit(intent, path, NEAR_CANDIDATE_METERS).isPresent()).count();
    }

    @Override
    public Optional<String> driverTopic(RouteOffer route) {
        return people.driverProfile(route.getDriver().getId())
                .map(profile -> "/topic/driver/" + profile.getId() + "/passenger-intents");
    }

    private void tellDriver(PassengerIntent intent, RouteOffer route, RouteFit fit) {
        PassengerIntentNotificationDTO notification = new PassengerIntentNotificationDTO();
        notification.setIntentId(intent.getId());
        notification.setPassengerId(intent.getPassenger().getId());
        notification.setPassengerName(firstName(intent.getPassenger()));
        notification.setStopName(String.format(Locale.ROOT, "%.4f, %.4f", intent.getPickupLatitude(), intent.getPickupLongitude()));
        notification.setStopLatitude(intent.getPickupLatitude());
        notification.setStopLongitude(intent.getPickupLongitude());
        notification.setRouteOfferId(route.getId());
        notification.setRouteOriginName(route.getOriginStop().getName());
        notification.setRouteDestinationName(route.getDestinationStop().getName());
        notification.setDistanceMeters(fit.pickup().distanceMeters());
        driverTopic(route).ifPresent(topic -> messages.convertAndSend(topic, notification));
    }

    /** Sürücü kabul edene kadar yalnızca ilk ad: haber, yoldaki birden çok sürücüye gider. */
    private static String firstName(User user) {
        String name = user.getFullName();
        return name == null || name.isBlank() ? "Yolcu" : name.trim().split("\\s+")[0];
    }

    /** Yolda, bu yolcuyla çok sık gitmemiş uygun bir sürücü var mı? */
    private boolean someoneElsePasses(PassengerIntent intent) {
        return trips.findAllByStatusOrderByStartedAtDesc(TripSessionStatus.STARTED).stream()
                .map(TripSession::getRouteOffer)
                .filter(route -> reachable(intent.getPassenger(), intent.getContext(), route, true))
                .anyMatch(route -> fit(intent, path(route), NEAR_ROUTE_METERS).isPresent());
    }

    /**
     * Aynı mod ve (şirket yolculuğunda) aynı şirket; kişi kendi rotasının yolcusu olamaz.
     * @param skipUsualDriver çok sık gidilen sürücü de elensin mi (başka sürücü varsa evet)
     */
    private boolean reachable(User passenger, ContextType context, RouteOffer route, boolean skipUsualDriver) {
        if (route.getContext() != context || route.getDriver().getId().equals(passenger.getId())) {
            return false;
        }
        Pairing.Fit pair = pairing.between(passenger.getId(), route.getDriver().getId());
        if (pair == Pairing.Fit.BLOCKED || (skipUsualDriver && !pair.allowed())) {
            return false;
        }
        if (context != ContextType.COMPANY) {
            return !route.isCompanyOnly();
        }
        return route.getCompany() != null && people.membership(passenger)
                .map(CompanyMembership::getCompany)
                .filter(company -> company.getId().equals(route.getCompany().getId()))
                .isPresent();
    }

    private List<PassengerIntent> open(ContextType context) {
        return intents.findAllByStatusAndContextAndExpiresAtAfter(PassengerIntentStatus.OPEN, context, LocalDateTime.now());
    }

    private static Optional<RouteFit> fit(PassengerIntent intent, List<RouteGeometryPointDTO> path, int maxDistanceMeters) {
        return RouteFit.of(path, intent.getPickupLatitude(), intent.getPickupLongitude(),
                intent.getDropoffLatitude(), intent.getDropoffLongitude(), maxDistanceMeters);
    }

    private static boolean stillWaiting(PassengerIntent intent) {
        return WAITING.contains(intent.getStatus()) && intent.getExpiresAt().isAfter(LocalDateTime.now());
    }

    private PassengerIntent lock(Long id) {
        return intents.findByIdForUpdate(id).orElseThrow(() -> new NotFoundException("Niyet bulunamadı: " + id));
    }

    private List<RouteGeometryPointDTO> path(RouteOffer route) {
        if (route.getRoutePathJson() == null || route.getRoutePathJson().isBlank()) {
            return List.of();
        }
        try {
            return json.readValue(route.getRoutePathJson(), PATH_TYPE);
        } catch (JacksonException exception) {
            return List.of();
        }
    }

    private PassengerIntentResponseDTO toResponse(PassengerIntent intent) {
        PassengerIntentResponseDTO dto = new PassengerIntentResponseDTO();
        dto.setId(intent.getId());
        dto.setPickupLatitude(intent.getPickupLatitude());
        dto.setPickupLongitude(intent.getPickupLongitude());
        dto.setDropoffLatitude(intent.getDropoffLatitude());
        dto.setDropoffLongitude(intent.getDropoffLongitude());
        // Yolun en yakın noktası sürücünün evinin önü olabilir: kabul edilmeden yolcuya gitmez.
        if (intent.getStatus() == PassengerIntentStatus.ACCEPTED) {
            dto.setSnappedPickupLatitude(intent.getSnappedPickupLatitude());
            dto.setSnappedPickupLongitude(intent.getSnappedPickupLongitude());
            dto.setSnappedDropoffLatitude(intent.getSnappedDropoffLatitude());
            dto.setSnappedDropoffLongitude(intent.getSnappedDropoffLongitude());
        }
        dto.setMatchedRouteOfferId(intent.getMatchedRouteOfferId());
        dto.setStatus(intent.getStatus().name());
        dto.setContext(intent.getContext().name());
        dto.setCreatedAt(intent.getCreatedAt());
        dto.setExpiresAt(intent.getExpiresAt());
        return dto;
    }
}
