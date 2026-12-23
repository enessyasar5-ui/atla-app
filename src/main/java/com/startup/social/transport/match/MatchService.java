package com.startup.social.transport.match;

import com.startup.social.transport.pairing.Pairing;
import com.startup.social.transport.road.NightRule;
import com.startup.social.transport.road.OwnStop;
import com.startup.social.exception.NotFoundException;
import com.startup.social.config.FeatureFlags;
import com.startup.social.dto.RideRequestCreateRequestDTO;
import com.startup.social.dto.RouteMatchRequestDTO;
import com.startup.social.dto.RouteMatchResponseDTO;
import com.startup.social.dto.StopSuggestionRequestDTO;
import com.startup.social.dto.VirtualStopResponseDTO;
import com.startup.social.entity.CompanyMembership;
import com.startup.social.entity.ContextType;
import com.startup.social.entity.RouteOffer;
import com.startup.social.entity.TripSession;
import com.startup.social.entity.User;
import com.startup.social.entity.VirtualStop;
import com.startup.social.exception.BadRequestException;
import com.startup.social.exception.ForbiddenException;
import com.startup.social.transport.offer.RouteOffers;
import com.startup.social.transport.road.RoadSnapResult;
import com.startup.social.transport.road.RoadSnapService;
import com.startup.social.transport.road.StopPointSelector;
import com.startup.social.transport.shared.Inputs;
import com.startup.social.transport.shared.People;
import com.startup.social.transport.stop.Stops;
import com.startup.social.transport.trip.Trips;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
class MatchService implements Matches {

    private static final int DEFAULT_MAX_PICKUP_WALK_METERS = 900;
    private static final int DEFAULT_MAX_DESTINATION_WALK_METERS = 1_200;

    private final RouteOffers routes;
    private final Trips trips;
    private final Stops stops;
    private final People people;
    private final RoadSnapService roads;
    private final Pairing pairing;
    private final NightRule night;
    private final FeatureFlags features;
    private final StopRules rules;
    private final RouteFinder finder;
    private final NearbyDrivers nearby;

    MatchService(RouteOffers routes, Trips trips, Stops stops, People people, RoadSnapService roads, Pairing pairing,
                 NightRule night, FeatureFlags features, StopRules rules, RouteFinder finder, NearbyDrivers nearby) {
        this.routes = routes;
        this.trips = trips;
        this.stops = stops;
        this.people = people;
        this.roads = roads;
        this.pairing = pairing;
        this.night = night;
        this.features = features;
        this.rules = rules;
        this.finder = finder;
        this.nearby = nearby;
    }

    @Transactional
    @Override
    public List<RouteMatchResponseDTO> find(User user, RouteMatchRequestDTO request) {
        Inputs.checkCoordinate(request.getPickupLatitude(), request.getPickupLongitude(), "pickup");
        Inputs.checkCoordinate(request.getDestinationLatitude(), request.getDestinationLongitude(), "destination");

        ContextType context = Inputs.context(request.getContext());
        Optional<CompanyMembership> membership =
                people.membership(user);
        int requestedSeats = normalizeRequestedSeats(request.getRequestedSeats());
        int maxPickupWalkMeters = maxWalk(request.getMaxPickupWalkMeters(), DEFAULT_MAX_PICKUP_WALK_METERS);
        int maxDestinationWalkMeters = maxWalk(request.getMaxDestinationWalkMeters(), DEFAULT_MAX_DESTINATION_WALK_METERS);
        RoadSnapResult pickupSnap = roads.snapToNearestRoad(
                request.getPickupLatitude(),
                request.getPickupLongitude()
        );
        RoadSnapResult destinationSnap = roads.snapToNearestRoad(
                request.getDestinationLatitude(),
                request.getDestinationLongitude()
        );

        List<TripSession> activeSessions = trips.allActive();
        Set<Long> approvedDriverIds = people.approvedDriverIds(activeSessions.stream()
                .map(tripSession -> tripSession.getRouteOffer().getDriver().getId())
                .collect(Collectors.toSet()));

        Map<Long, Pairing.Fit> fits = pairing.withDrivers(user.getId(), approvedDriverIds);

        List<RouteMatchResponseDTO> found = activeSessions
                .stream()
                .filter(tripSession -> approvedDriverIds.contains(tripSession.getRouteOffer().getDriver().getId()))
                .filter(tripSession -> tripSession.getRouteOffer().getContext() == context)
                .filter(tripSession -> !tripSession.getRouteOffer().getDriver().getId().equals(user.getId()))
                .filter(tripSession -> routes.visibleTo(tripSession.getRouteOffer(), context, membership))
                .filter(tripSession -> fits.get(tripSession.getRouteOffer().getDriver().getId()) != Pairing.Fit.BLOCKED)
                .map(tripSession -> finder.match(
                        tripSession.getRouteOffer(),
                        tripSession,
                        request,
                        pickupSnap,
                        destinationSnap,
                        requestedSeats,
                        maxPickupWalkMeters,
                        maxDestinationWalkMeters,
                        null
                ))
                .filter(Objects::nonNull)
                .toList();

        // Çok sık gidilen sürücü yalnızca başka uygun sürücü yoksa önerilir: yolcu yolda kalmasın.
        boolean someoneElse = found.stream()
                .anyMatch(candidate -> candidate.isRequestable() && fits.get(candidate.getDriverId()).allowed());
        return found.stream()
                .filter(candidate -> !someoneElse || fits.get(candidate.getDriverId()).allowed())
                .peek(candidate -> candidate.setMeetOthers(fits.get(candidate.getDriverId()) != Pairing.Fit.OK))
                .sorted(Comparator
                        .comparing((RouteMatchResponseDTO candidate) -> !candidate.isRequestable())
                        .thenComparing(RouteMatchResponseDTO::isMeetOthers)
                        .thenComparingInt(candidate -> Inputs.metersOrFar(candidate.getPickupWalkMeters())
                                + Inputs.metersOrFar(candidate.getDestinationWalkMeters()))
                        .thenComparing(RouteMatchResponseDTO::getActiveTripStartedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .collect(Collectors.toList());
    }

    @Override
    public RouteMatchResponseDTO check(RouteOffer routeOffer,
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
        int maxPickupWalkMeters = maxWalk(request.getMaxPickupWalkMeters(), DEFAULT_MAX_PICKUP_WALK_METERS);
        int maxDestinationWalkMeters = maxWalk(request.getMaxDestinationWalkMeters(), DEFAULT_MAX_DESTINATION_WALK_METERS);

        RoadSnapResult pickupSnap = roads.snapToNearestRoad(
                request.getPickupLatitude(),
                request.getPickupLongitude()
        );
        RoadSnapResult destinationSnap = roads.snapToNearestRoad(
                request.getDestinationLatitude(),
                request.getDestinationLongitude()
        );

        OwnStop own = request.isOwnPickup() ? rules.requireOwnStop(routeOffer, request) : null;
        RouteMatchResponseDTO match = finder.match(
                routeOffer,
                activeTrip,
                matchRequest,
                pickupSnap,
                destinationSnap,
                requestedSeats,
                maxPickupWalkMeters,
                maxDestinationWalkMeters,
                own == null ? null : new StopPointSelector.StopPoint(own.latitude(), own.longitude(), own.offsetMeters(),
                        own.walkMeters(), StopPointSelector.PointType.OWN, null)
        );
        match.setOwnPickup(own == null ? null : own.verdict().name());
        return match;
    }

    @Override
    @Transactional
    public OwnStop checkOwnStop(User user, Long routeOfferId, Double latitude, Double longitude) {
        features.require("own-stop");
        Inputs.checkCoordinate(latitude, longitude, "stop");
        RouteOffer route = routes.find(routeOfferId);
        if (trips.active(routeOfferId).isEmpty() || !routes.visibleTo(route, route.getContext(), people.membership(user))) {
            throw new NotFoundException("Route offer not found with id: " + routeOfferId);
        }
        return rules.ownStop(route, latitude, longitude);
    }

    @Override
    @Transactional
    public VirtualStopResponseDTO suggestStop(User user, StopSuggestionRequestDTO request) {
        if (request.getLatitude() == null || request.getLongitude() == null) {
            throw new BadRequestException("Latitude and longitude are required");
        }

        RouteOffer targetRoute = null;
        if (request.getRouteOfferId() != null) {
            RouteOffer routeOffer = routes.find(request.getRouteOfferId());
            if (routeOffer.getContext() == ContextType.COMPANY) {
                CompanyMembership activeMembership = people.membership(user)
                        .orElseThrow(() -> new ForbiddenException("COMPANY_MEMBERSHIP_REQUIRED", "Company rides require an active company membership"));
                if (routeOffer.getCompany() == null
                        || !routeOffer.getCompany().getId().equals(activeMembership.getCompany().getId())) {
                    throw new ForbiddenException("OTHER_COMPANY", "This company ride belongs to a different company");
                }
            }
            targetRoute = routeOffer;
        }

        VirtualStop saved = stops.suggest(user, request);
        nearby.tell(user, saved, targetRoute, request.getLatitude(), request.getLongitude());
        return stops.describe(saved);
    }

    private int maxWalk(Integer requestedMaxWalkMeters, int defaultValue) {
        if (requestedMaxWalkMeters == null || requestedMaxWalkMeters <= 0) {
            return night.walk(defaultValue);
        }
        return night.walk(requestedMaxWalkMeters);
    }

    private static int normalizeRequestedSeats(Integer requestedSeats) {
        if (requestedSeats == null || requestedSeats <= 0) {
            return 1;
        }
        return requestedSeats;
    }

}
