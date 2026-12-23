package com.startup.social.transport.request;

import com.startup.social.transport.pairing.Pairing;
import com.startup.social.account.Accounts;
import com.startup.social.config.FeatureFlags;
import com.startup.social.dto.RideRequestCreateRequestDTO;
import com.startup.social.dto.RideRequestResponseDTO;
import com.startup.social.dto.RouteMatchRequestDTO;
import com.startup.social.dto.RouteMatchResponseDTO;
import com.startup.social.entity.CompanyMembership;
import com.startup.social.entity.ContextType;
import com.startup.social.entity.DriverApplicationStatus;
import com.startup.social.entity.DriverProfile;
import com.startup.social.entity.RideRequest;
import com.startup.social.entity.RideRequestStatus;
import com.startup.social.entity.RouteOffer;
import com.startup.social.entity.TripSession;
import com.startup.social.entity.User;
import com.startup.social.entity.VirtualStop;
import com.startup.social.exception.ApiException;
import com.startup.social.exception.BadRequestException;
import com.startup.social.exception.ConflictException;
import com.startup.social.exception.ForbiddenException;
import com.startup.social.exception.NotFoundException;
import com.startup.social.feature.push.PushService;
import com.startup.social.feature.referral.ReferralService;
import com.startup.social.repository.RideRequestRepository;
import com.startup.social.subscription.Subscriptions;
import com.startup.social.driver.DriverPoints;
import com.startup.social.transport.waiting.WaitingPassengers;
import com.startup.social.transport.match.Matches;
import com.startup.social.transport.offer.RouteBookings;
import com.startup.social.transport.offer.RouteOffers;
import com.startup.social.transport.offer.RouteView;
import com.startup.social.transport.shared.Inputs;
import com.startup.social.transport.shared.People;
import com.startup.social.transport.stop.Stops;
import com.startup.social.transport.trip.Trips;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
class RideRequestService implements RideRequests {

    private static final int DEFAULT_REQUESTED_SEATS = 1;
    private static final int MAX_BOARDING_PIN_ATTEMPTS = 5;
    /** "Gelmedi": sürücü durakta en az bu kadar bekledikten sonra işaretleyebilir. */
    private static final long NO_SHOW_MIN_WAIT_SECONDS = 180;
    private static final SecureRandom PIN_RANDOM = new SecureRandom();

    private final RideRequestRepository rideRequests;
    private final Subscriptions subscriptions;
    private final RouteOffers routes;
    private final RouteBookings bookings;
    private final Trips trips;
    private final Matches matches;
    private final Stops stops;
    private final People people;
    private final DriverPoints points;
    private final ReferralService referrals;
    private final PushService pushes;
    private final FeatureFlags features;
    private final WaitingPassengers waiting;
    private final Accounts accounts;
    private final Pairing pairing;

    RideRequestService(RideRequestRepository rideRequests, Subscriptions subscriptions, RouteOffers routes,
                       RouteBookings bookings, Trips trips, Matches matches, Stops stops, People people,
                       DriverPoints points, ReferralService referrals, PushService pushes, FeatureFlags features,
                       WaitingPassengers waiting, Accounts accounts, Pairing pairing) {
        this.rideRequests = rideRequests;
        this.subscriptions = subscriptions;
        this.routes = routes;
        this.bookings = bookings;
        this.trips = trips;
        this.matches = matches;
        this.stops = stops;
        this.people = people;
        this.points = points;
        this.referrals = referrals;
        this.pushes = pushes;
        this.features = features;
        this.waiting = waiting;
        this.accounts = accounts;
        this.pairing = pairing;
    }

    @Transactional
    @Override
    public RideRequestResponseDTO create(User user, RideRequestCreateRequestDTO request) {
        // Kilitli okuma: koltuk sayimi ile talep kaydi arasinda baska talep araya giremez.
        RouteOffer routeOffer = routes.lock(request.getRouteOfferId());
        int requestedSeats = normalizeRequestedSeats(request.getRequestedSeats());

        if (routeOffer.getDriver().getId().equals(user.getId())) {
            throw new ConflictException("Driver cannot create a ride request for their own route");
        }

        // Askiya alinmis / reddedilmis sürücü yolcu alamaz.
        if (people.approvedDriverIds(Set.of(routeOffer.getDriver().getId())).isEmpty()) {
            throw new ConflictException("This driver is not currently accepting passengers");
        }

        // Askıya alınmış sürücüyle aynı yanıt: engellenen kişi engellendiğini anlamasın.
        Pairing.Fit pair = pairing.between(user.getId(), routeOffer.getDriver().getId());
        if (pair == Pairing.Fit.BLOCKED) {
            throw new ConflictException("This driver is not currently accepting passengers");
        }

        TripSession activeTrip = trips.active(routeOffer.getId())
                .orElseThrow(() -> new ConflictException("TRIP_NOT_STARTED", "Ride requests can only be created for active trips"));

        Optional<CompanyMembership> membership = Optional.empty();
        if (routeOffer.getContext() == ContextType.COMPANY) {
            CompanyMembership activeMembership = people.membership(user)
                    .orElseThrow(() -> new ForbiddenException("COMPANY_MEMBERSHIP_REQUIRED", "Company rides require an active company membership"));

            if (routeOffer.getCompany() == null
                    || !routeOffer.getCompany().getId().equals(activeMembership.getCompany().getId())) {
                throw new ForbiddenException("OTHER_COMPANY", "This company ride belongs to a different company");
            }
            membership = Optional.of(activeMembership);
        }

        ensureSubscriptionIfRequired(user, routeOffer.getContext());

        boolean hasActiveRequest = rideRequests.findAllByRouteOfferId(routeOffer.getId()).stream()
                .anyMatch(existing -> existing.getPassenger().getId().equals(user.getId())
                        && EnumSet.of(RideRequestStatus.PENDING, RideRequestStatus.APPROVED).contains(existing.getStatus()));
        if (hasActiveRequest) {
            throw new ConflictException("ALREADY_REQUESTED", "You already have an active ride request for this route");
        }

        int reservedSeats = bookings.bookedSeats(routeOffer.getId());

        if (reservedSeats + requestedSeats > routeOffer.getAvailableSeats()) {
            throw new ConflictException("NOT_ENOUGH_SEATS", "Not enough seats left on this route");
        }

        if (pair == Pairing.Fit.TOO_OFTEN && !stillSuggested(user, routeOffer, request, requestedSeats)) {
            throw new ConflictException("MEET_OTHERS", "Bu sürücüyle son günlerde çok yolculuk yaptın; şimdi başka bir sürücü dene");
        }

        RouteMatchResponseDTO routeMatch = null;
        VirtualStop selectedOriginStop;
        VirtualStop selectedDestinationStop;

        if (hasCoordinateRideRequest(request)) {
            requireCompleteCoordinateRideRequest(request);
            routeMatch = matches.check(routeOffer, activeTrip, request, requestedSeats);
            if (!routeMatch.isRequestable()) {
                throw new ConflictException("Ride request is not available for this route: " + routeMatch.getRejectionReason());
            }
            selectedOriginStop = stops.saveForRide(
                    user,
                    routeOffer,
                    safeStopName(request.getPickupName(), "Sanal durak"),
                    routeMatch.getPickupLatitude(),
                    routeMatch.getPickupLongitude()
            );
            selectedDestinationStop = stops.saveForRide(
                    user,
                    routeOffer,
                    safeStopName(request.getDestinationName(), "Hedefe en yakin inis"),
                    routeMatch.getDropoffLatitude(),
                    routeMatch.getDropoffLongitude()
            );
        } else {
            selectedOriginStop = resolveRideRequestStop(
                    user,
                    request.getOriginStopId(),
                    routeOffer.getOriginStop(),
                    "origin"
            );
            selectedDestinationStop = resolveRideRequestStop(
                    user,
                    request.getDestinationStopId(),
                    routeOffer.getDestinationStop(),
                    "destination"
            );
        }
        stops.checkPair(routeOffer.getContext(), membership, selectedOriginStop, selectedDestinationStop);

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
        RideRequest savedRequest = rideRequests.save(rideRequest);
        push(routeOffer.getDriver().getId(), "Yeni yolcu talebi",
                user.getFullName() + " rotana katılmak istiyor.", "request-" + savedRequest.getId());
        return toRideRequestResponse(savedRequest, user);
    }

    @Transactional(readOnly = true)
    @Override
    public List<RideRequestResponseDTO> list(User user) {
        boolean approvedDriver = people.driverProfile(user.getId())
                .map(driverProfile -> driverProfile.getStatus() == DriverApplicationStatus.APPROVED)
                .orElse(false);

        List<RideRequest> visible = approvedDriver
                ? rideRequests.findAllByRouteOffer_Driver_IdOrderByCreatedAtDesc(user.getId())
                : rideRequests.findAllByPassengerIdOrderByCreatedAtDesc(user.getId());

        return visible.stream()
                .map(rideRequest -> toRideRequestResponse(rideRequest, user))
                .collect(Collectors.toList());
    }

    @Transactional
    @Override
    public RideRequestResponseDTO changeStatus(User user, Long rideRequestId, RideRequestStatus nextStatus) {
        RideRequest rideRequest = lock(rideRequestId);

        RideRequestStatus previousStatus = rideRequest.getStatus();
        boolean isDriver = rideRequest.getRouteOffer().getDriver().getId().equals(user.getId());
        boolean isPassenger = rideRequest.getPassenger().getId().equals(user.getId());

        switch (nextStatus) {
            case APPROVED -> {
                if (!isDriver) {
                    throw new ForbiddenException("Only the route driver can approve ride requests");
                }
                ensureCurrentStatus(rideRequest, RideRequestStatus.PENDING, "Only pending ride requests can be approved");
                if (pairing.between(rideRequest.getPassenger().getId(), user.getId()) == Pairing.Fit.BLOCKED) {
                    throw new ConflictException("NOT_AVAILABLE", "Bu yolcu artık uygun değil");
                }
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
        RideRequest savedRideRequest = rideRequests.save(rideRequest);
        // Geometriyi yalnızca rotanın waypoint kümesi gerçekten değişebildiğinde yeniden çiz.
        // PENDING bir talebi iptal/red etmek waypoint'leri etkilemez (PENDING zaten waypoint değil);
        // gereksiz recompute, az önce geçerli olan yolcu pickup'ını rotadan uzaklaştırıp
        // "iptal edince tekrar talep oluşturulamıyor" durumuna yol açıyordu.
        boolean stopSetMayChange = nextStatus == RideRequestStatus.APPROVED
                || nextStatus == RideRequestStatus.COMPLETED
                || (EnumSet.of(RideRequestStatus.CANCELLED, RideRequestStatus.REJECTED).contains(nextStatus)
                        && previousStatus == RideRequestStatus.APPROVED);
        if (stopSetMayChange) {
            routes.redraw(savedRideRequest.getRouteOffer());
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
            awardedPoints = points.award(savedRideRequest);
            referrals.onRideCompleted(savedRideRequest);
        }

        RideRequestResponseDTO response = toRideRequestResponse(savedRideRequest, user);
        response.setDriverRewardPointsAwarded(awardedPoints);

        DriverProfile driverProfile = people.driverProfile(savedRideRequest.getRouteOffer().getDriver().getId())
                .orElse(null);
        if (driverProfile != null) {
            response.setDriverRewardPointBalance(driverProfile.getRewardPointBalance());
        }
        return response;
    }

    /**
     * Sürücü, yolcunun ekranındaki 4 haneli PIN'i girer → biniş onaylanır. Yanlış araca binmeyi ve
     * "binmeden puan" istismarını önler. 5 yanlış denemede kilitlenir (yolcu yeniden talep etmeli).
     */
    @Transactional(noRollbackFor = ApiException.class)
    @Override
    public RideRequestResponseDTO boardWithPin(User driver, Long rideRequestId, String pin) {
        RideRequest rideRequest = lock(rideRequestId);
        if (!rideRequest.getRouteOffer().getDriver().getId().equals(driver.getId())) {
            throw new ForbiddenException("Only the route driver can enter the boarding PIN");
        }
        ensureCurrentStatus(rideRequest, RideRequestStatus.APPROVED, "Only approved ride requests can be boarded");
        trips.active(rideRequest.getRouteOffer().getId())
                .orElseThrow(() -> new ConflictException("NO_ACTIVE_TRIP", "Boarding can only be confirmed during an active trip"));
        if (rideRequest.getPassengerBoardedAt() != null) {
            return toRideRequestResponse(rideRequest, driver);
        }
        int attempts = rideRequest.getBoardingPinAttempts() == null ? 0 : rideRequest.getBoardingPinAttempts();
        if (attempts >= MAX_BOARDING_PIN_ATTEMPTS) {
            throw new ConflictException("PIN_LOCKED", "Çok fazla yanlış deneme. Yolcu talebi iptal edip yeniden göndermeli.");
        }
        if (rideRequest.getBoardingPin() == null || pin == null
                || !MessageDigest.isEqual(rideRequest.getBoardingPin().getBytes(), pin.trim().getBytes())) {
            rideRequest.setBoardingPinAttempts(attempts + 1);
            rideRequests.save(rideRequest);
            throw new BadRequestException("WRONG_PIN", "PIN yanlış (" + (MAX_BOARDING_PIN_ATTEMPTS - attempts - 1) + " deneme kaldı)");
        }
        rideRequest.setPassengerBoardedAt(LocalDateTime.now());
        return toRideRequestResponse(rideRequests.save(rideRequest), driver);
    }

    /**
     * Yolcu "bindim" onayi. Yalnizca talebin yolcusu, onayli talepte ve yolculuk aktifken verebilir.
     * Puan bu onaya baglidir; boylece sürücü tek basina "tamamlandi" diyerek puan toplayamaz.
     */
    @Transactional
    @Override
    public RideRequestResponseDTO board(User user, Long rideRequestId) {
        RideRequest rideRequest = lock(rideRequestId);

        if (!rideRequest.getPassenger().getId().equals(user.getId())) {
            throw new ForbiddenException("Only the passenger can confirm boarding");
        }
        if (features.isEnabled("boarding-pin")) {
            throw new ConflictException("PIN_REQUIRED", "Binişi sürücü, ekranındaki PIN'i girerek onaylar");
        }
        ensureCurrentStatus(rideRequest, RideRequestStatus.APPROVED, "Only approved ride requests can be boarded");
        trips.active(rideRequest.getRouteOffer().getId())
                .orElseThrow(() -> new ConflictException("NO_ACTIVE_TRIP", "Boarding can only be confirmed during an active trip"));

        if (rideRequest.getPassengerBoardedAt() == null) {
            rideRequest.setPassengerBoardedAt(LocalDateTime.now());
            rideRequest = rideRequests.save(rideRequest);
        }
        return toRideRequestResponse(rideRequest, user);
    }

    @Transactional
    @Override
    public RideRequestResponseDTO startWaiting(User driver, Long rideRequestId) {
        RideRequest rideRequest = lock(rideRequestId);
        if (!rideRequest.getRouteOffer().getDriver().getId().equals(driver.getId())) {
            throw new ForbiddenException("Only the route driver can start waiting");
        }
        ensureCurrentStatus(rideRequest, RideRequestStatus.APPROVED, "Only approved ride requests can be waited for");
        if (rideRequest.getDriverWaitStartedAt() == null) {
            rideRequest.setDriverWaitStartedAt(LocalDateTime.now());
            rideRequest = rideRequests.save(rideRequest);
            push(rideRequest.getPassenger().getId(), "Sürücün durakta",
                    "Sürücün biniş noktasında seni bekliyor (3 dk).", "approach-" + rideRequest.getId());
        }
        return toRideRequestResponse(rideRequest, driver);
    }

    @Transactional
    @Override
    public RideRequestResponseDTO markNoShow(User driver, Long rideRequestId) {
        RideRequest rideRequest = lock(rideRequestId);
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
        accounts.addNoShow(passenger.getId());
        RideRequest saved = rideRequests.save(rideRequest);
        routes.redraw(saved.getRouteOffer());
        push(passenger.getId(), "Sürücü seni bulamadı",
                "Sürücü durakta 3 dakika bekledi ve yoluna devam etti. Tekrarlayan gelmemeler hesabını kısıtlayabilir.",
                "noshow-" + saved.getId());
        return toRideRequestResponse(saved, driver);
    }

    @Override
    @Transactional
    public RideRequestResponseDTO acceptWaiting(User driver, Long intentId) {
        WaitingPassengers.Claim plan = waiting.claim(driver, intentId);
        RideRequestCreateRequestDTO request = new RideRequestCreateRequestDTO();
        request.setRouteOfferId(plan.routeOfferId());
        request.setRequestedSeats(1);
        request.setPickupLatitude(plan.pickupLatitude());
        request.setPickupLongitude(plan.pickupLongitude());
        request.setDestinationLatitude(plan.dropoffLatitude());
        request.setDestinationLongitude(plan.dropoffLongitude());
        request.setPickupName("Yakında yolcu binişi");
        request.setDestinationName("Yakında yolcu inişi");
        RideRequestResponseDTO created = create(plan.passenger(), request);
        return changeStatus(driver, created.getId(), RideRequestStatus.APPROVED);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Rider> approvedRiders(Long routeOfferId) {
        return rideRequests.findAllByRouteOfferIdAndStatus(routeOfferId, RideRequestStatus.APPROVED).stream()
                .map(ride -> new Rider(ride.getId(), ride.getPassenger().getId(), ride.getPassengerBoardedAt() != null,
                        ride.getOriginStop().getLatitude(), ride.getOriginStop().getLongitude()))
                .toList();
    }

    /** Arama bu sürücüyü gösteriyorsa (başka uygun sürücü yoksa) talep de kabul edilir; iki ekran çelişmez. */
    private boolean stillSuggested(User passenger, RouteOffer route, RideRequestCreateRequestDTO request, int seats) {
        RouteMatchRequestDTO search = new RouteMatchRequestDTO();
        search.setContext(route.getContext().name());
        search.setRequestedSeats(seats);
        if (hasCoordinateRideRequest(request)) {
            search.setPickupLatitude(request.getPickupLatitude());
            search.setPickupLongitude(request.getPickupLongitude());
            search.setDestinationLatitude(request.getDestinationLatitude());
            search.setDestinationLongitude(request.getDestinationLongitude());
            search.setMaxPickupWalkMeters(request.getMaxPickupWalkMeters());
            search.setMaxDestinationWalkMeters(request.getMaxDestinationWalkMeters());
        } else {
            search.setPickupLatitude(route.getOriginStop().getLatitude());
            search.setPickupLongitude(route.getOriginStop().getLongitude());
            search.setDestinationLatitude(route.getDestinationStop().getLatitude());
            search.setDestinationLongitude(route.getDestinationStop().getLongitude());
        }
        return matches.find(passenger, search).stream().anyMatch(match -> match.getRouteOfferId().equals(route.getId()));
    }

    /** Önce rota kilitlenir, talep ondan sonra okunur: aynı anda gelen ikinci istek güncel durumu görür. */
    private RideRequest lock(Long rideRequestId) {
        rideRequests.findRouteOfferIdById(rideRequestId).ifPresent(routes::lock);
        return rideRequests.findById(rideRequestId)
                .orElseThrow(() -> new NotFoundException("Ride request not found with id: " + rideRequestId));
    }

    private void push(Long userId, String title, String body, String tag) {
        pushes.notifyUser(userId, title, body, "/transport", tag);
    }

    private void ensureSubscriptionIfRequired(User user, ContextType context) {
        if (context != ContextType.COMPANY && subscriptions.activeUntil(user.getId()).isEmpty()) {
            throw new ForbiddenException("SUBSCRIPTION_REQUIRED", "Active subscription is required for individual ride requests");
        }
    }

    private static void ensureCurrentStatus(RideRequest rideRequest,
                                     RideRequestStatus expectedStatus,
                                     String message) {
        if (rideRequest.getStatus() != expectedStatus) {
            throw new ConflictException(message);
        }
    }

    private static String newBoardingPin() {
        return String.format("%04d", PIN_RANDOM.nextInt(10_000));
    }

    private static int normalizeRequestedSeats(Integer requestedSeats) {
        if (requestedSeats == null || requestedSeats <= 0) {
            return DEFAULT_REQUESTED_SEATS;
        }
        return requestedSeats;
    }

    private static boolean hasCoordinateRideRequest(RideRequestCreateRequestDTO request) {
        return request.getPickupLatitude() != null
                || request.getPickupLongitude() != null
                || request.getDestinationLatitude() != null
                || request.getDestinationLongitude() != null;
    }

    private static void requireCompleteCoordinateRideRequest(RideRequestCreateRequestDTO request) {
        Inputs.checkCoordinate(request.getPickupLatitude(), request.getPickupLongitude(), "pickup");
        Inputs.checkCoordinate(request.getDestinationLatitude(), request.getDestinationLongitude(), "destination");
    }

    private VirtualStop resolveRideRequestStop(User user,
                                               Long requestedStopId,
                                               VirtualStop defaultStop,
                                               String label) {
        if (requestedStopId == null) {
            return defaultStop;
        }
        return stops.find(user, requestedStopId, label);
    }

    private static String safeStopName(String requestedName, String fallback) {
        return requestedName == null || requestedName.isBlank() ? fallback : requestedName.trim();
    }

    private static void applyRouteMatchToRideRequest(RideRequest rideRequest, RouteMatchResponseDTO routeMatch) {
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
        rideRequest.setOwnPickup(routeMatch.getOwnPickup());
        rideRequest.setMatchProvider(routeMatch.getPickupSnapProvider()
                + "+"
                + routeMatch.getDestinationSnapProvider()
                + "+ROUTE_POLYLINE");
    }

    /** Bakan kişi yolcuysa ve talep onaylıysa PIN'i ekler (sürücü PIN'i asla görmez). */
    private RideRequestResponseDTO toRideRequestResponse(RideRequest rideRequest, User viewer) {
        RideRequestResponseDTO dto = toRideRequestResponse(rideRequest);
        boolean pinFlow = features.isEnabled("boarding-pin");
        dto.setBoardingPinRequired(pinFlow);
        if (pinFlow
                && viewer != null
                && rideRequest.getPassenger().getId().equals(viewer.getId())
                && rideRequest.getStatus() == RideRequestStatus.APPROVED
                && rideRequest.getPassengerBoardedAt() == null) {
            dto.setBoardingPin(rideRequest.getBoardingPin());
        }
        boolean isDriver = viewer != null && rideRequest.getRouteOffer().getDriver().getId().equals(viewer.getId());
        if (!isDriver && rideRequest.getStatus() != RideRequestStatus.APPROVED) {
            showOnlyTheArea(dto, rideRequest);
        }
        return dto;
    }

    /** Sürücü kabul etmeden önce (ve yolculuk bittikten sonra) yolcu, sürücünün evi yerine semtini görür. */
    private void showOnlyTheArea(RideRequestResponseDTO dto, RideRequest rideRequest) {
        RouteOffer route = rideRequest.getRouteOffer();
        RouteView.Ends ends = routes.publicEnds(route);
        if (!ends.hidden()) {
            return;
        }
        RouteView.Place origin = ends.origin();
        RouteView.Place destination = ends.destination();
        dto.setRouteOriginStopId(origin.stopId());
        dto.setRouteOriginStopName(origin.name());
        dto.setRouteOriginLatitude(origin.latitude());
        dto.setRouteOriginLongitude(origin.longitude());
        dto.setRouteDestinationStopId(destination.stopId());
        dto.setRouteDestinationStopName(destination.name());
        dto.setRouteDestinationLatitude(destination.latitude());
        dto.setRouteDestinationLongitude(destination.longitude());
        // Yolcu nokta seçmediyse biniş yeri rotanın başıdır, yani yine ev olabilir
        if (Stops.same(rideRequest.getOriginStop(), route.getOriginStop())) {
            dto.setOriginStopId(origin.stopId());
            dto.setOriginStopName(origin.name());
            dto.setOriginLatitude(origin.latitude());
            dto.setOriginLongitude(origin.longitude());
        }
        if (Stops.same(rideRequest.getDestinationStop(), route.getDestinationStop())) {
            dto.setDestinationStopId(destination.stopId());
            dto.setDestinationStopName(destination.name());
            dto.setDestinationLatitude(destination.latitude());
            dto.setDestinationLongitude(destination.longitude());
        }
        // Onaydan sonra gerçek başlangıçtan ölçülmüş olabilir
        dto.setPickupRouteOffsetMeters(null);
        dto.setDropoffRouteOffsetMeters(null);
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
            trips.active(routeOffer.getId())
                    .ifPresent(trip -> dto.setActiveTripId(trip.getId()));
        }
        dto.setDriverName(routeOffer.getDriver().getFullName());
        people.driverProfile(routeOffer.getDriver().getId())
                .map(DriverProfile::getVehicleProfile)
                .ifPresent(vehicle -> {
                    dto.setDriverPlateNumber(vehicle.getPlateNumber());
                    dto.setDriverVehicleType(vehicle.getVehicleType());
                    dto.setDriverVehicleBrandModel(vehicle.getBrandModel());
                    dto.setDriverVehicleColor(vehicle.getColor());
                });
        dto.setOwnPickup(rideRequest.getOwnPickup());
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
}
