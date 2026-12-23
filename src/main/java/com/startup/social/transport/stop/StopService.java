package com.startup.social.transport.stop;

import com.startup.social.dto.StopSuggestionRequestDTO;
import com.startup.social.dto.VirtualStopResponseDTO;
import com.startup.social.entity.CompanyMembership;
import com.startup.social.entity.ContextType;
import com.startup.social.entity.RouteOffer;
import com.startup.social.entity.StopSuggestion;
import com.startup.social.entity.StopType;
import com.startup.social.entity.User;
import com.startup.social.entity.VirtualStop;
import com.startup.social.exception.BadRequestException;
import com.startup.social.exception.ForbiddenException;
import com.startup.social.exception.NotFoundException;
import com.startup.social.repository.StopSuggestionRepository;
import com.startup.social.repository.VirtualStopRepository;
import com.startup.social.transport.road.RoutePolylineMatcher;
import com.startup.social.transport.shared.Inputs;
import com.startup.social.transport.shared.People;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
class StopService implements Stops {

    private static final int DEFAULT_RADIUS_METERS = 150;
    private static final double SAME_POINT_TOLERANCE = 0.00001;

    private final VirtualStopRepository stops;
    private final StopSuggestionRepository suggestions;
    private final People people;

    StopService(VirtualStopRepository stops, StopSuggestionRepository suggestions, People people) {
        this.stops = stops;
        this.suggestions = suggestions;
        this.people = people;
    }

    @Override
    @Transactional(readOnly = true)
    public List<VirtualStopResponseDTO> list(ContextType context, User user) {
        Optional<CompanyMembership> membership = people.membership(user);
        return stops.findAll().stream()
                .filter(VirtualStop::isActive)
                .filter(stop -> !stop.isTemporaryStop() || ownedBy(stop, user))
                .filter(stop -> visible(stop, context, membership))
                .map(this::describe)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public VirtualStop suggest(User user, StopSuggestionRequestDTO request) {
        StopSuggestion suggestion = new StopSuggestion();
        suggestion.setUser(user);
        suggestion.setName(request.getName());
        suggestion.setLatitude(request.getLatitude());
        suggestion.setLongitude(request.getLongitude());
        suggestion.setReason(request.getReason());
        suggestion.setStatus("CREATED");
        suggestion.setCreatedAt(LocalDateTime.now());
        suggestions.save(suggestion);

        VirtualStop virtualStop = new VirtualStop();
        virtualStop.setName(request.getName());
        virtualStop.setLatitude(request.getLatitude());
        virtualStop.setLongitude(request.getLongitude());
        virtualStop.setRadiusMeters(DEFAULT_RADIUS_METERS);
        virtualStop.setStopType(StopType.PUBLIC);
        virtualStop.setActive(true);
        virtualStop.setTemporaryStop(true);
        virtualStop.setCreatedBy(user);
        return stops.save(virtualStop);
    }

    @Override
    public VirtualStopResponseDTO describe(VirtualStop stop) {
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

    private VirtualStop find(Long stopId, String label) {
        if (stopId == null) {
            throw new BadRequestException("Selected " + label + " stop is required");
        }
        return stops.findById(stopId)
                .orElseThrow(() -> new NotFoundException(Inputs.capitalize(label) + " stop not found"));
    }

    /** Geçici durak çoğu zaman birinin evidir: listede görünmez, kimliği tahmin edilerek de alınamaz. */
    @Override
    public VirtualStop find(User user, Long stopId, String label) {
        VirtualStop stop = find(stopId, label);
        if (stop.isTemporaryStop() && !ownedBy(stop, user)) {
            throw new NotFoundException(Inputs.capitalize(label) + " stop not found");
        }
        return stop;
    }

    private static boolean ownedBy(VirtualStop stop, User user) {
        return stop.getCreatedBy() != null && stop.getCreatedBy().getId().equals(user.getId());
    }

    @Override
    public VirtualStop saveForRoute(User user, ContextType context, Optional<CompanyMembership> membership, StopChoice choice) {
        if (choice.stopId() != null) {
            return find(user, choice.stopId(), choice.label());
        }
        Inputs.checkCoordinate(choice.latitude(), choice.longitude(), choice.label());
        VirtualStop stop = stops.findFirstByCreatedBy_IdAndTemporaryStopTrueAndLatitudeBetweenAndLongitudeBetween(
                user.getId(),
                choice.latitude() - SAME_POINT_TOLERANCE,
                choice.latitude() + SAME_POINT_TOLERANCE,
                choice.longitude() - SAME_POINT_TOLERANCE,
                choice.longitude() + SAME_POINT_TOLERANCE
        ).orElseGet(VirtualStop::new);
        return stops.save(fill(stop, user, context, membership, choice));
    }

    @Override
    public VirtualStop draftForRoute(User user, ContextType context, Optional<CompanyMembership> membership, StopChoice choice) {
        if (choice.stopId() != null) {
            return find(user, choice.stopId(), choice.label());
        }
        Inputs.checkCoordinate(choice.latitude(), choice.longitude(), choice.label());
        return fill(new VirtualStop(), user, context, membership, choice);
    }

    @Override
    public VirtualStop saveForRide(User user,
                                                 RouteOffer route,
                                                 String name,
                                                 Double latitude,
                                                 Double longitude) {
        VirtualStop virtualStop = new VirtualStop();
        virtualStop.setName(name);
        virtualStop.setStopType(StopType.PUBLIC);
        virtualStop.setLatitude(latitude);
        virtualStop.setLongitude(longitude);
        virtualStop.setRadiusMeters(DEFAULT_RADIUS_METERS);
        virtualStop.setActive(true);
        virtualStop.setTemporaryStop(true);
        virtualStop.setCreatedBy(user);
        virtualStop.setCompany(route.getCompany());
        virtualStop.setEvent(route.getEvent());
        return stops.save(virtualStop);
    }

    @Override
    public List<VirtualStop> between(ContextType context,
                                                  Optional<CompanyMembership> membership,
                                                  VirtualStop originStop,
                                                  VirtualStop destinationStop) {
        return stops.findAll().stream()
                .filter(VirtualStop::isActive)
                .filter(stop -> !stop.isTemporaryStop())
                .filter(stop -> visible(stop, context, membership))
                .filter(stop -> !Stops.same(stop, originStop))
                .filter(stop -> !Stops.same(stop, destinationStop))
                .filter(stop -> RoutePolylineMatcher.distanceMeters(
                        stop.getLatitude(),
                        stop.getLongitude(),
                        originStop.getLatitude(),
                        originStop.getLongitude()
                ) > DEFAULT_RADIUS_METERS)
                .filter(stop -> RoutePolylineMatcher.distanceMeters(
                        stop.getLatitude(),
                        stop.getLongitude(),
                        destinationStop.getLatitude(),
                        destinationStop.getLongitude()
                ) > DEFAULT_RADIUS_METERS)
                .toList();
    }

    @Override
    public void checkPair(ContextType context, Optional<CompanyMembership> membership, VirtualStop origin, VirtualStop destination) {
        if (origin.getId() != null && origin.getId().equals(destination.getId())) {
            throw new BadRequestException("Origin and destination stops must be different");
        }
        checkAccess(context, membership, origin, "origin");
        checkAccess(context, membership, destination, "destination");
    }

    private static void checkAccess(ContextType context,
                                    Optional<CompanyMembership> membership,
                                    VirtualStop stop,
                                    String label) {
        if (context == ContextType.COMPANY) {
            if (membership.isEmpty()) {
                throw new ForbiddenException("COMPANY_MEMBERSHIP_REQUIRED", "Company routes require an active company membership");
            }

            if (!visible(stop, context, membership)) {
                throw new BadRequestException("Selected " + label + " stop is outside your company network");
            }
            return;
        }

        if (!visible(stop, context, membership)) {
            throw new BadRequestException("Selected " + label + " stop is not available in individual mode");
        }
    }

    private static boolean visible(VirtualStop stop,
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

    private static VirtualStop fill(VirtualStop stop, User user, ContextType context, Optional<CompanyMembership> membership, StopChoice choice) {
        stop.setName(choice.name() == null || choice.name().isBlank() ? choice.fallbackName() : choice.name().trim());
        stop.setLatitude(choice.latitude());
        stop.setLongitude(choice.longitude());
        stop.setRadiusMeters(DEFAULT_RADIUS_METERS);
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
        return stop;
    }
}
