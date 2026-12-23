package com.startup.social.transport.match;

import com.startup.social.transport.pairing.Pairing;
import com.startup.social.transport.road.NightRule;
import com.startup.social.transport.road.OwnStop;
import com.startup.social.transport.objection.StopObjections;
import com.startup.social.exception.ConflictException;
import com.startup.social.exception.NotFoundException;
import com.startup.social.config.FeatureFlags;
import com.startup.social.dto.PassengerIntentNotificationDTO;
import com.startup.social.dto.RideRequestCreateRequestDTO;
import com.startup.social.dto.RouteGeometryPointDTO;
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
import com.startup.social.feature.hazard.StopHazardService;
import com.startup.social.transport.waiting.WaitingPassengers;
import com.startup.social.transport.offer.RouteBookings;
import com.startup.social.transport.offer.RouteOffers;
import com.startup.social.transport.offer.RouteView;
import com.startup.social.transport.road.BusStopIndex;
import com.startup.social.transport.road.NoStopRange;
import com.startup.social.transport.road.RoadSnapResult;
import com.startup.social.transport.road.RoadSnapService;
import com.startup.social.transport.road.RoutePolylineMatch;
import com.startup.social.transport.road.RoutePolylineMatcher;
import com.startup.social.transport.road.StopPointSelector;
import com.startup.social.transport.road.WalkingDistanceService;
import com.startup.social.transport.shared.Inputs;
import com.startup.social.transport.shared.People;
import com.startup.social.transport.stop.Stops;
import com.startup.social.transport.trip.Trips;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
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
    private static final int MIN_PICKUP_DROPOFF_ROUTE_GAP_METERS = 100;
    private static final int NOTIFY_RADIUS_METERS = 2_000;
    /** Yürüme sınırı kuş uçuşu yarıçaptır; gerçek yaya yolu en fazla bu kadar uzun olabilir. */
    private static final double MAX_WALK_DETOUR_FACTOR = 1.5;
    private static final int MAX_WALK_DETOUR_EXTRA_METERS = 250;

    private final RouteOffers routes;
    private final RouteBookings bookings;
    private final Trips trips;
    private final Stops stops;
    private final People people;
    private final RoadSnapService roads;
    private final BusStopIndex busStops;
    private final WalkingDistanceService walking;
    private final StopHazardService hazards;
    private final SimpMessagingTemplate messages;
    private final StopObjections objections;
    private final WaitingPassengers waiting;
    private final Pairing pairing;
    private final NightRule night;
    private final FeatureFlags features;

    MatchService(RouteOffers routes, RouteBookings bookings, Trips trips, Stops stops, People people,
                 RoadSnapService roads, BusStopIndex busStops, WalkingDistanceService walking,
                 StopHazardService hazards, SimpMessagingTemplate messages,
                 StopObjections objections, WaitingPassengers waiting, Pairing pairing, NightRule night, FeatureFlags features) {
        this.routes = routes;
        this.bookings = bookings;
        this.trips = trips;
        this.stops = stops;
        this.people = people;
        this.roads = roads;
        this.busStops = busStops;
        this.walking = walking;
        this.hazards = hazards;
        this.messages = messages;
        this.objections = objections;
        this.waiting = waiting;
        this.pairing = pairing;
        this.night = night;
        this.features = features;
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
                .map(tripSession -> buildRouteMatchResponse(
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

        OwnStop own = request.isOwnPickup() ? requireOwnStop(routeOffer, request) : null;
        RouteMatchResponseDTO match = buildRouteMatchResponse(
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
        return ownStop(route, latitude, longitude);
    }

    private OwnStop requireOwnStop(RouteOffer route, RideRequestCreateRequestDTO request) {
        features.require("own-stop");
        OwnStop own = ownStop(route, request.getPickupLatitude(), request.getPickupLongitude());
        if (own.verdict() == OwnStop.Verdict.FORBIDDEN) {
            throw new ConflictException("OWN_STOP_FORBIDDEN", "Bu noktada yolcu alınamaz: " + own.reason());
        }
        if (own.verdict() == OwnStop.Verdict.DOUBTFUL && !request.isOwnPickupConfirmed()) {
            throw new ConflictException("OWN_STOP_NEEDS_CONFIRMATION", "Yolun türü belli değil; uyarıyı onaylaman gerekiyor");
        }
        return own;
    }

    private OwnStop ownStop(RouteOffer route, double latitude, double longitude) {
        RouteView view = routes.viewForOthers(route);
        List<RouteGeometryPointDTO> path = view.path();
        if (path.size() < 2) {
            throw new ConflictException("ROUTE_GEOMETRY_MISSING", "Rotanın yolu henüz hesaplanmadı");
        }
        OwnStop spot = OwnStop.check(path, allNoStopRanges(view), latitude, longitude);
        return spot.disputable() && objections.approvedNear(latitude, longitude) ? spot.approved() : spot;
    }

    /** Yol kuralları ve sürücülerin "burada durulmaz" bildirimleri birlikte. */
    private List<NoStopRange> allNoStopRanges(RouteView view) {
        List<NoStopRange> ranges = new ArrayList<>(view.noStopRanges());
        ranges.addAll(hazards.rangesFor(view.path()));
        return night.ranges(ranges);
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
        tellNearbyDrivers(user, saved, targetRoute, request.getLatitude(), request.getLongitude());
        return stops.describe(saved);
    }

    private RouteMatchResponseDTO buildRouteMatchResponse(RouteOffer routeOffer,
                                                          TripSession activeTrip,
                                                          RouteMatchRequestDTO request,
                                                          RoadSnapResult pickupSnap,
                                                          RoadSnapResult destinationSnap,
                                                          int requestedSeats,
                                                          int maxPickupWalkMeters,
                                                          int maxDestinationWalkMeters,
                                                          StopPointSelector.StopPoint ownPickup) {
        // Biniş yeri yalnızca görünen yoldan seçilir: evin önüne iğne koyup tam yerini öğrenmek mümkün olmasın.
        RouteView view = routes.viewForOthers(routeOffer);
        List<RouteGeometryPointDTO> routePath = view.path();
        RouteMatchResponseDTO dto = baseRouteMatchResponse(routeOffer, activeTrip, request, pickupSnap, destinationSnap, requestedSeats, view);
        if (routePath.size() < 2) {
            dto.setRequestable(false);
            dto.setRejectionReason("ROUTE_GEOMETRY_MISSING");
            dto.setMatchQuality("UNAVAILABLE");
            return dto;
        }

        // Biniş/iniş noktası: önce rotadaki ESHOT durağı, sonra ana cadde, son çare ara sokak.
        // Otoyol/rampa/kavşak/köprü/tünel kesin yasak; hızlı yollarda yalnızca durak cebi (bkz. StopPointSelector).
        List<NoStopRange> noStopRanges = allNoStopRanges(view);
        Optional<StopPointSelector.StopPoint> pickupPoint = ownPickup != null ? Optional.of(ownPickup) : StopPointSelector.select(
                routePath, noStopRanges,
                busStops.within(request.getPickupLatitude(), request.getPickupLongitude(), maxPickupWalkMeters),
                request.getPickupLatitude(), request.getPickupLongitude(), maxPickupWalkMeters);
        Optional<StopPointSelector.StopPoint> dropoffPoint = StopPointSelector.select(
                routePath, noStopRanges,
                busStops.within(request.getDestinationLatitude(), request.getDestinationLongitude(), maxDestinationWalkMeters),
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
        int reservedSeats = bookings.bookedSeats(routeOffer.getId());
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

    /**
     * Uygun görünen eşleşmede kuş uçuşu mesafeyi Google'ın gerçek yaya rotasıyla değiştirir.
     * Gerçek yol çok uzunsa (otoyolun karşısı, karşıya geçit yok) eşleşme reddedilir.
     */
    private void applyRealWalkingDistances(RouteMatchResponseDTO dto,
                                           RouteMatchRequestDTO request,
                                           int maxPickupWalkMeters,
                                           int maxDestinationWalkMeters) {
        Optional<WalkingDistanceService.WalkRoute> pickupWalk = walking.walkingRoute(
                request.getPickupLatitude(), request.getPickupLongitude(), dto.getPickupLatitude(), dto.getPickupLongitude());
        Optional<WalkingDistanceService.WalkRoute> destinationWalk = walking.walkingRoute(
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
                                                         RouteView view) {
        RouteMatchResponseDTO dto = new RouteMatchResponseDTO();
        dto.setRouteOfferId(routeOffer.getId());
        dto.setActiveTripId(activeTrip.getId());
        dto.setDriverId(routeOffer.getDriver().getId());
        dto.setDriverName(routeOffer.getDriver().getFullName());
        dto.setContext(routeOffer.getContext().name());
        dto.setActiveTripStartedAt(activeTrip.getStartedAt());
        RouteView.Place origin = view.ends().origin();
        RouteView.Place destination = view.ends().destination();
        dto.setRouteOriginStopId(origin.stopId());
        dto.setRouteOriginStopName(origin.name());
        dto.setRouteOriginLatitude(origin.latitude());
        dto.setRouteOriginLongitude(origin.longitude());
        dto.setRouteDestinationStopId(destination.stopId());
        dto.setRouteDestinationStopName(destination.name());
        dto.setRouteDestinationLatitude(destination.latitude());
        dto.setRouteDestinationLongitude(destination.longitude());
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
        dto.setRouteDistanceMeters(view.distanceMeters());
        dto.setRouteDurationSeconds(view.durationSeconds());
        dto.setRoutingProvider(routeOffer.getRoutingProvider());
        dto.setRouteEncodedPolyline(view.encodedPolyline());
        dto.setRoutePath(view.path());
        return dto;
    }

    private static String routeMatchRejectionReason(int requestedSeats,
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

    private static String classifyMatchQuality(int pickupWalkMeters,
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

    private void tellNearbyDrivers(User passenger,
                                                     VirtualStop stop,
                                                     RouteOffer targetRoute,
                                                     double lat,
                                                     double lng) {
        List<TripSession> activeSessions = trips.allActive();
        ContextType passengerContext = passenger.getActiveContext() == null
                ? ContextType.INDIVIDUAL
                : passenger.getActiveContext();
        Optional<CompanyMembership> membership =
                people.membership(passenger);

        Set<Long> blocked = pairing.blockedWith(passenger.getId());
        for (TripSession session : activeSessions) {
            RouteOffer route = session.getRouteOffer();
            if (route == null || route.getDriver() == null || blocked.contains(route.getDriver().getId())) continue;

            // If passenger specified a route, only notify that driver
            if (targetRoute != null && !route.getId().equals(targetRoute.getId())) continue;

            // Baglam + sirket kapsami: kurumsal yolcu yalnizca kendi sirketinin sürücüsüne ulasir
            if (route.getContext() != passengerContext
                    || !routes.visibleTo(route, passengerContext, membership)) continue;

            int distanceMeters = nearestDistanceToRoute(lat, lng, route);
            if (distanceMeters > NOTIFY_RADIUS_METERS) continue;

            PassengerIntentNotificationDTO notification = new PassengerIntentNotificationDTO();
            notification.setPassengerId(passenger.getId());
            notification.setPassengerName(passenger.getFullName() == null ? "Yolcu" : passenger.getFullName().trim().split("\\s+")[0]); // kabul edilene kadar yalnızca ilk ad
            notification.setVirtualStopId(stop.getId());
            notification.setStopName(stop.getName());
            notification.setStopLatitude(lat);
            notification.setStopLongitude(lng);
            notification.setRouteOfferId(route.getId());
            notification.setRouteOriginName(route.getOriginStop() != null ? route.getOriginStop().getName() : "");
            notification.setRouteDestinationName(route.getDestinationStop() != null ? route.getDestinationStop().getName() : "");
            notification.setDistanceMeters(distanceMeters);

            waiting.driverTopic(route).ifPresent(topic -> messages.convertAndSend(topic, notification));
        }
    }

    /** Yolun çizgisine uzaklık (köşe noktalarına değil). */
    private int nearestDistanceToRoute(double lat, double lng, RouteOffer route) {
        List<RouteGeometryPointDTO> path = routes.pathForMatching(route);
        return path.size() < 2 ? Integer.MAX_VALUE : RoutePolylineMatcher.findNearestPoint(path, lat, lng).distanceMeters();
    }
}
