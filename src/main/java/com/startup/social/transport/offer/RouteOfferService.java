package com.startup.social.transport.offer;

import com.startup.social.transport.pairing.Pairing;
import com.startup.social.config.FeatureFlags;
import com.startup.social.dto.RouteCandidateRequestDTO;
import com.startup.social.dto.RouteCandidateResponseDTO;
import com.startup.social.dto.RouteGeometryPointDTO;
import com.startup.social.dto.RouteOfferRequestDTO;
import com.startup.social.dto.RouteOfferResponseDTO;
import com.startup.social.dto.RoutePreviewRequestDTO;
import com.startup.social.dto.RoutePreviewResponseDTO;
import com.startup.social.entity.CompanyMembership;
import com.startup.social.entity.ContextType;
import com.startup.social.entity.Event;
import com.startup.social.entity.RouteOffer;
import com.startup.social.entity.TripSession;
import com.startup.social.entity.TripSessionStatus;
import com.startup.social.entity.User;
import com.startup.social.entity.VirtualStop;
import com.startup.social.exception.BadRequestException;
import com.startup.social.exception.ConflictException;
import com.startup.social.exception.ForbiddenException;
import com.startup.social.exception.NotFoundException;
import com.startup.social.event.Events;
import com.startup.social.repository.RouteOfferRepository;
import com.startup.social.transport.waiting.WaitingPassengers;
import com.startup.social.transport.road.NoStopRange;
import com.startup.social.transport.road.RouteGeometryResult;
import com.startup.social.transport.road.RouteGeometryService;
import com.startup.social.transport.shared.Inputs;
import com.startup.social.transport.shared.People;
import com.startup.social.transport.stop.StopChoice;
import com.startup.social.transport.stop.Stops;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
class RouteOfferService implements RouteOffers {

    private final RouteOfferRepository routes;
    private final Events events;
    private final RoutePath path;
    private final RouteViews views;
    private final RouteCandidates options;
    private final RouteGeometryService geometry;
    private final RouteBookings bookings;
    private final RouteTrips trips;
    private final Stops stops;
    private final People people;
    private final WaitingPassengers waiting;
    private final Pairing pairing;
    private final FeatureFlags features;

    RouteOfferService(RouteOfferRepository routes, Events events, RoutePath path, RouteViews views, RouteCandidates options,
                      RouteGeometryService geometry, RouteBookings bookings, RouteTrips trips, Stops stops,
                      People people, WaitingPassengers waiting, Pairing pairing, FeatureFlags features) {
        this.routes = routes;
        this.events = events;
        this.path = path;
        this.views = views;
        this.options = options;
        this.geometry = geometry;
        this.bookings = bookings;
        this.trips = trips;
        this.stops = stops;
        this.people = people;
        this.waiting = waiting;
        this.pairing = pairing;
        this.features = features;
    }

    @Transactional
    @Override
    public List<RouteOfferResponseDTO> list(ContextType context,
                                                       User user,
                                                       boolean activeOnly) {
        Optional<CompanyMembership> membership =
                people.membership(user);

        Set<Long> approvedFor = bookings.approvedRoutes(user.getId());
        Set<Long> blocked = pairing.blockedWith(user.getId());
        List<RouteOffer> scopedRoutes = routes.findAllByOrderByDepartureTimeAsc().stream()
                .filter(route -> route.getContext() == context)
                .filter(route -> visibleTo(route, context, membership))
                .filter(route -> !blocked.contains(route.getDriver().getId()))
                .collect(Collectors.toList());
        scopedRoutes = onlyApprovedDrivers(scopedRoutes);

        List<Long> routeIds = scopedRoutes.stream().map(RouteOffer::getId).collect(Collectors.toList());
        Map<Long, TripSession> activeTripsByRouteId = trips.active(routeIds);

        return scopedRoutes.stream()
                .map(route -> new ListedRoute(route, activeTripsByRouteId.get(route.getId())))
                .filter(candidate -> !activeOnly || candidate.activeTrip() != null)
                .sorted(Comparator
                        .comparing(ListedRoute::activeTrip, Comparator.nullsLast(Comparator.comparing(TripSession::getStartedAt).reversed()))
                        .thenComparing(candidate -> candidate.route().getDepartureTime()))
                .peek(candidate -> path.ensure(candidate.route()))
                .map(candidate -> toRouteResponse(candidate.route(), candidate.activeTrip(),
                        candidate.route().getDriver().getId().equals(user.getId()) || approvedFor.contains(candidate.route().getId())
                                ? views.exact(candidate.route()) : views.forOthers(candidate.route())))
                .collect(Collectors.toList());
    }

    @Transactional
    @Override
    public List<RouteOfferResponseDTO> mine(User user) {
        people.requireApprovedDriver(user);

        List<RouteOffer> driverRoutes = routes.findAllByOrderByDepartureTimeAsc().stream()
                .filter(route -> route.getDriver().getId().equals(user.getId()))
                .collect(Collectors.toList());

        List<Long> routeIds = driverRoutes.stream().map(RouteOffer::getId).collect(Collectors.toList());
        Map<Long, TripSession> activeTripsByRouteId = trips.active(routeIds);

        return driverRoutes.stream()
                .sorted(Comparator
                        .comparing((RouteOffer route) -> activeTripsByRouteId.get(route.getId()), Comparator.nullsLast(Comparator.comparing(TripSession::getStartedAt).reversed()))
                        .thenComparing(RouteOffer::getDepartureTime))
                .peek(path::ensure)
                .map(route -> toRouteResponse(route, activeTripsByRouteId.get(route.getId())))
                .collect(Collectors.toList());
    }

    /** Bu etkinliğe giden, yaklaşan ya da şu an aktif sürüşler (yalnızca onaylı sürücüler, kullanıcının görebildikleri). */
    @Transactional(readOnly = true)
    @Override
    public List<EventRide> toEvent(User user, Long eventId) {
        if (!features.isEnabled("event-rides")) {
            return List.of();
        }
        Optional<CompanyMembership> membership = people.membership(user);
        LocalDateTime from = LocalDateTime.now().minusHours(3);
        Set<Long> blocked = pairing.blockedWith(user.getId());
        List<RouteOffer> offers = onlyApprovedDrivers(routes.findAllByOrderByDepartureTimeAsc().stream()
                .filter(route -> route.getEvent() != null && route.getEvent().getId().equals(eventId))
                .filter(route -> !route.getDriver().getId().equals(user.getId()))
                .filter(route -> route.getDepartureTime() == null || route.getDepartureTime().isAfter(from))
                .filter(route -> visibleTo(route, route.getContext(), membership))
                .filter(route -> !blocked.contains(route.getDriver().getId()))
                .collect(Collectors.toList()));
        return offers.stream().map(route -> {
            boolean active = trips.active(route.getId()).isPresent();
            int remaining = Math.max(0, route.getAvailableSeats() - bookings.bookedSeats(route.getId()));
            String fullName = route.getDriver().getFullName();
            return new EventRide(route.getId(), fullName == null ? null : fullName.trim().split("\\s+")[0],
                    route.getDepartureTime(), remaining,
                    route.getOriginStop() == null ? null : views.publicEnds(route).origin().name(), active,
                    route.getDestinationStop() == null ? null : route.getDestinationStop().getLatitude(),
                    route.getDestinationStop() == null ? null : route.getDestinationStop().getLongitude());
        }).filter(view -> view.remainingSeats() > 0).toList();
    }

    @Transactional(readOnly = true)
    @Override
    public RoutePreviewResponseDTO preview(User user, RoutePreviewRequestDTO request) {
        people.requireApprovedDriver(user);

        ContextType context = Inputs.context(request.getContext());
        Optional<CompanyMembership> membership =
                people.membership(user);
        VirtualStop originStop = stops.find(user, request.getOriginStopId(), "origin");
        VirtualStop destinationStop = stops.find(user, request.getDestinationStopId(), "destination");

        stops.checkPair(context, membership, originStop, destinationStop);

        RouteGeometryResult result = geometry.computeRoute(originStop, destinationStop, List.of());
        return toRoutePreviewResponse(context, originStop, destinationStop, result);
    }

    @Transactional(readOnly = true)
    @Override
    public List<RouteCandidateResponseDTO> candidates(User user, RouteCandidateRequestDTO request) {
        people.requireApprovedDriver(user);

        ContextType context = Inputs.context(request.getContext());
        Optional<CompanyMembership> membership =
                people.membership(user);

        VirtualStop originStop = stops.draftForRoute(user, context, membership, new StopChoice(
                request.getOriginStopId(), request.getOriginLatitude(), request.getOriginLongitude(),
                request.getOriginName(), "Driver origin", "origin"));
        VirtualStop destinationStop = stops.draftForRoute(user, context, membership, new StopChoice(
                request.getDestinationStopId(), request.getDestinationLatitude(), request.getDestinationLongitude(),
                request.getDestinationName(), "Driver destination", "destination"));

        stops.checkPair(context, membership, originStop, destinationStop);

        return options.find(context, membership, originStop, destinationStop)
                .stream()
                .map(candidate -> {
                    RouteCandidateResponseDTO dto = toRouteCandidateResponse(candidate);
                    List<RouteGeometryPointDTO> line = (candidate.geometry() != null && candidate.geometry().routePath() != null)
                            ? candidate.geometry().routePath() : List.of();
                    dto.setNearbyIntentCount(waiting.countAlong(context, line));
                    return dto;
                })
                .toList();
    }

    @Transactional
    @Override
    public RouteOfferResponseDTO create(User user, RouteOfferRequestDTO request) {
        people.requireApprovedDriver(user);

        ContextType context = Inputs.context(request.getContext());
        Optional<CompanyMembership> membership =
                people.membership(user);

        VirtualStop originStop = stops.saveForRoute(user, context, membership, new StopChoice(
                request.getOriginStopId(), request.getOriginLatitude(), request.getOriginLongitude(),
                request.getOriginName(), "Driver origin", "origin"));
        VirtualStop destinationStop = stops.saveForRoute(user, context, membership, new StopChoice(
                request.getDestinationStopId(), request.getDestinationLatitude(), request.getDestinationLongitude(),
                request.getDestinationName(), "Driver destination", "destination"));

        stops.checkPair(context, membership, originStop, destinationStop);

        RouteOffer routeOffer = routes
                .findFirstByDriver_IdAndContextAndOriginStop_IdAndDestinationStop_IdOrderByDepartureTimeDesc(
                        user.getId(),
                        context,
                        originStop.getId(),
                        destinationStop.getId()
                )
                // Etkinlige bagli rota ile normal rota (ayni duraklar) birbirinin uzerine yazilmasin.
                .filter(existing -> Objects.equals(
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
            RouteCandidateResult selectedCandidate = options.find(context, membership, originStop, destinationStop)
                    .stream()
                    .filter(candidate -> candidate.candidateKey().equals(request.getSelectedCandidateKey()))
                    .findFirst()
                    .orElseThrow(() -> new ConflictException("CANDIDATE_EXPIRED", "Secilen rota adayi artik gecerli degil"));
            path.apply(routeOffer, selectedCandidate);
        } else {
            path.applyDirect(routeOffer);
        }

        if (context == ContextType.COMPANY) {
            CompanyMembership companyMembership = membership
                    .orElseThrow(() -> new ForbiddenException("COMPANY_MEMBERSHIP_REQUIRED", "Company routes require an active company membership"));
            routeOffer.setCompany(companyMembership.getCompany());
        }

        if (request.getEventId() != null) {
            Event event = events.find(request.getEventId());
            routeOffer.setEvent(event);
        }

        RouteOffer savedRouteOffer = routes.save(routeOffer);
        savedRouteOffer = path.redraw(savedRouteOffer, false);
        return toRouteResponse(savedRouteOffer);
    }

    @Transactional
    @Override
    public RouteOfferResponseDTO changeSeats(User user, Long routeOfferId, int availableSeats) {
        people.requireApprovedDriver(user);

        if (availableSeats < 1 || availableSeats > 6) {
            throw new BadRequestException("Available seats must be between 1 and 6");
        }

        RouteOffer routeOffer = lock(routeOfferId);

        if (!routeOffer.getDriver().getId().equals(user.getId())) {
            throw new ForbiddenException("Only the route driver can update available seats");
        }

        int reservedSeats = bookings.bookedSeats(routeOffer.getId());

        if (availableSeats < reservedSeats) {
            throw new ConflictException("Available seats cannot be lower than pending and approved requests");
        }

        routeOffer.setAvailableSeats(availableSeats);
        RouteOffer savedRoute = routes.save(routeOffer);
        TripSession activeTrip = trips.active(savedRoute.getId()).orElse(null);
        return toRouteResponse(savedRoute, activeTrip);
    }

    @Override
    public RouteOffer find(Long routeOfferId) {
        return routes.findById(routeOfferId).orElseThrow(() -> notFound(routeOfferId));
    }

    @Override
    public RouteOffer lock(Long routeOfferId) {
        return routes.findByIdForUpdate(routeOfferId).orElseThrow(() -> notFound(routeOfferId));
    }

    private static NotFoundException notFound(Long routeOfferId) {
        return new NotFoundException("Route offer not found with id: " + routeOfferId);
    }

    @Override
    public boolean visibleTo(RouteOffer routeOffer,
                                            ContextType context,
                                            Optional<CompanyMembership> membership) {
        if (context == ContextType.COMPANY) {
            return membership.isPresent()
                    && routeOffer.getCompany() != null
                    && routeOffer.getCompany().getId().equals(membership.get().getCompany().getId());
        }
        return !routeOffer.isCompanyOnly();
    }

    @Override
    public RouteView viewForOthers(RouteOffer route) {
        return views.forOthers(route);
    }

    @Override
    public RouteView.Ends publicEnds(RouteOffer route) {
        return views.publicEnds(route);
    }

    @Override
    public void ensurePath(RouteOffer route) {
        path.ensure(route);
    }

    @Override
    public void redraw(RouteOffer route) {
        path.redraw(route, true);
    }

    @Override
    public List<RouteGeometryPointDTO> path(RouteOffer route) {
        return path.path(route);
    }

    @Override
    public List<RouteGeometryPointDTO> pathForMatching(RouteOffer route) {
        return path.pathForMatching(route);
    }

    @Override
    public List<NoStopRange> noStopRanges(RouteOffer route) {
        return path.noStopRanges(route);
    }

    private static int normalizeAvailableSeats(int requestedSeats) {
        if (requestedSeats <= 0) {
            return 4;
        }
        return Math.min(requestedSeats, 6);
    }

    private List<RouteOffer> onlyApprovedDrivers(List<RouteOffer> routes) {
        Set<Long> approved = people.approvedDriverIds(routes.stream()
                .map(route -> route.getDriver().getId())
                .collect(Collectors.toSet()));
        return routes.stream()
                .filter(route -> approved.contains(route.getDriver().getId()))
                .collect(Collectors.toList());
    }

    private RouteOfferResponseDTO toRouteResponse(RouteOffer routeOffer) {
        return toRouteResponse(routeOffer, null);
    }

    /** Sürücünün kendi ekranı: her şey tam görünür. */
    private RouteOfferResponseDTO toRouteResponse(RouteOffer routeOffer,
                                                  TripSession activeTrip) {
        return toRouteResponse(routeOffer, activeTrip, views.exact(routeOffer));
    }

    private RouteOfferResponseDTO toRouteResponse(RouteOffer routeOffer,
                                                  TripSession activeTrip,
                                                  RouteView view) {
        RouteOfferResponseDTO dto = new RouteOfferResponseDTO();
        dto.setId(routeOffer.getId());
        dto.setDriverId(routeOffer.getDriver().getId());
        dto.setContext(routeOffer.getContext().name());
        dto.setDriverName(routeOffer.getDriver().getFullName());
        dto.setCompanyName(routeOffer.getCompany() != null ? routeOffer.getCompany().getName() : null);
        RouteView.Place origin = view.ends().origin();
        RouteView.Place destination = view.ends().destination();
        dto.setOriginStopId(origin.stopId());
        dto.setOriginStopName(origin.name());
        dto.setOriginLatitude(origin.latitude());
        dto.setOriginLongitude(origin.longitude());
        dto.setDestinationStopId(destination.stopId());
        dto.setDestinationStopName(destination.name());
        dto.setDestinationLatitude(destination.latitude());
        dto.setDestinationLongitude(destination.longitude());
        dto.setDepartureTime(routeOffer.getDepartureTime());
        dto.setAvailableSeats(routeOffer.getAvailableSeats());
        dto.setCompanyOnly(routeOffer.isCompanyOnly());
        dto.setRouteEncodedPolyline(view.encodedPolyline());
        dto.setRoutePath(view.path());
        dto.setRouteDistanceMeters(view.distanceMeters());
        dto.setRouteDurationSeconds(view.durationSeconds());
        dto.setRoutingProvider(routeOffer.getRoutingProvider());
        dto.setRoutingComputedAt(routeOffer.getRoutingComputedAt());
        dto.setCoveredStopCount(routeOffer.getCoveredStopCount());
        dto.setCoveredStopIds(path.coveredStopIds(routeOffer));
        dto.setRouteCandidateSource(routeOffer.getRouteCandidateSource());
        dto.setRouteCandidateWarning(routeOffer.getRouteCandidateWarning());
        dto.setActiveTripId(activeTrip != null ? activeTrip.getId() : null);
        dto.setActiveTripStatus(activeTrip != null ? activeTrip.getStatus().name() : null);
        dto.setActiveTripStartedAt(activeTrip != null ? activeTrip.getStartedAt() : null);
        dto.setActiveForPassengers(activeTrip != null && activeTrip.getStatus() == TripSessionStatus.STARTED);
        people.driverProfile(routeOffer.getDriver().getId()).ifPresent(driverProfile -> {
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

    private record ListedRoute(RouteOffer route, TripSession activeTrip) {
    }
}
