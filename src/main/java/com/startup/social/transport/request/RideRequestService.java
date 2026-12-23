package com.startup.social.transport.request;

import com.startup.social.transport.pairing.Pairing;
import com.startup.social.dto.RideRequestCreateRequestDTO;
import com.startup.social.dto.RideRequestResponseDTO;
import com.startup.social.entity.CompanyMembership;
import com.startup.social.entity.ContextType;
import com.startup.social.entity.DriverApplicationStatus;
import com.startup.social.entity.DriverProfile;
import com.startup.social.entity.RideRequest;
import com.startup.social.entity.RideRequestStatus;
import com.startup.social.entity.RouteOffer;
import com.startup.social.entity.TripSession;
import com.startup.social.entity.User;
import com.startup.social.exception.ApiException;
import com.startup.social.exception.BadRequestException;
import com.startup.social.exception.ConflictException;
import com.startup.social.exception.ForbiddenException;
import com.startup.social.feature.referral.Referrals;
import com.startup.social.repository.RideRequestRepository;
import com.startup.social.subscription.Subscriptions;
import com.startup.social.driver.DriverPoints;
import com.startup.social.transport.waiting.WaitingPassengers;
import com.startup.social.transport.offer.RouteBookings;
import com.startup.social.transport.offer.RouteOffers;
import com.startup.social.transport.shared.People;
import com.startup.social.transport.stop.Stops;
import com.startup.social.transport.trip.Trips;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
class RideRequestService implements RideRequests {

    private static final int DEFAULT_REQUESTED_SEATS = 1;

    private final RideRequestRepository rideRequests;
    private final Subscriptions subscriptions;
    private final RouteOffers routes;
    private final RouteBookings bookings;
    private final Trips trips;
    private final Stops stops;
    private final People people;
    private final DriverPoints points;
    private final Referrals referrals;
    private final WaitingPassengers waiting;
    private final Pairing pairing;
    private final RideStops rideStops;
    private final Rides rides;
    private final RideViews views;
    private final Boarding boarding;

    RideRequestService(RideRequestRepository rideRequests, Subscriptions subscriptions, RouteOffers routes,
                       RouteBookings bookings, Trips trips, Stops stops, People people,
                       DriverPoints points, Referrals referrals, WaitingPassengers waiting, Pairing pairing,
                       RideStops rideStops, Rides rides, RideViews views, Boarding boarding) {
        this.rideRequests = rideRequests;
        this.subscriptions = subscriptions;
        this.routes = routes;
        this.bookings = bookings;
        this.trips = trips;
        this.stops = stops;
        this.people = people;
        this.points = points;
        this.referrals = referrals;
        this.waiting = waiting;
        this.pairing = pairing;
        this.rideStops = rideStops;
        this.rides = rides;
        this.views = views;
        this.boarding = boarding;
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

        if (pair == Pairing.Fit.TOO_OFTEN && !rideStops.stillSuggested(user, routeOffer, request, requestedSeats)) {
            throw new ConflictException("MEET_OTHERS", "Bu sürücüyle son günlerde çok yolculuk yaptın; şimdi başka bir sürücü dene");
        }

        RideStops.Choice choice = rideStops.choose(user, routeOffer, activeTrip, request, requestedSeats);
        stops.checkPair(routeOffer.getContext(), membership, choice.origin(), choice.destination());

        RideRequest rideRequest = new RideRequest();
        rideRequest.setRouteOffer(routeOffer);
        rideRequest.setPassenger(user);
        rideRequest.setContext(routeOffer.getContext());
        rideRequest.setOriginStop(choice.origin());
        rideRequest.setDestinationStop(choice.destination());
        rideRequest.setRequestedSeats(requestedSeats);
        RideStops.remember(rideRequest, choice.match());
        rideRequest.setStatus(RideRequestStatus.PENDING);
        rideRequest.setEvent(routeOffer.getEvent());
        rideRequest.setCompany(routeOffer.getCompany());
        rideRequest.setCreatedAt(LocalDateTime.now());
        RideRequest savedRequest = rideRequests.save(rideRequest);
        rides.push(routeOffer.getDriver().getId(), "Yeni yolcu talebi",
                user.getFullName() + " rotana katılmak istiyor.", "request-" + savedRequest.getId());
        return views.of(savedRequest, user);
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
                .map(rideRequest -> views.of(rideRequest, user))
                .collect(Collectors.toList());
    }

    @Transactional
    @Override
    public RideRequestResponseDTO changeStatus(User user, Long rideRequestId, RideRequestStatus nextStatus) {
        RideRequest rideRequest = rides.lock(rideRequestId);

        RideRequestStatus previousStatus = rideRequest.getStatus();
        boolean isDriver = rideRequest.getRouteOffer().getDriver().getId().equals(user.getId());
        boolean isPassenger = rideRequest.getPassenger().getId().equals(user.getId());

        switch (nextStatus) {
            case APPROVED -> {
                if (!isDriver) {
                    throw new ForbiddenException("Only the route driver can approve ride requests");
                }
                Rides.ensureStatus(rideRequest, RideRequestStatus.PENDING, "Only pending ride requests can be approved");
                if (pairing.between(rideRequest.getPassenger().getId(), user.getId()) == Pairing.Fit.BLOCKED) {
                    throw new ConflictException("NOT_AVAILABLE", "Bu yolcu artık uygun değil");
                }
            }
            case COMPLETED -> {
                if (!isDriver) {
                    throw new ForbiddenException("Only the route driver can complete ride requests");
                }
                Rides.ensureStatus(rideRequest, RideRequestStatus.APPROVED, "Only approved ride requests can be completed");
            }
            case REJECTED -> {
                if (!isDriver) {
                    throw new ForbiddenException("Only the route driver can reject ride requests");
                }
                Rides.ensureStatus(rideRequest, RideRequestStatus.PENDING, "Only pending ride requests can be rejected");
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
            rideRequest.setBoardingPin(Boarding.newBoardingPin());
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
            rides.push(savedRideRequest.getPassenger().getId(), "Talebin kabul edildi",
                    savedRideRequest.getRouteOffer().getDriver().getFullName() + " seni alacak. Biniş noktasını kontrol et.",
                    "request-" + savedRideRequest.getId());
        } else if (nextStatus == RideRequestStatus.REJECTED) {
            rides.push(savedRideRequest.getPassenger().getId(), "Talebin kabul edilmedi",
                    "Başka bir sürücü deneyebilirsin.", "request-" + savedRideRequest.getId());
        } else if (nextStatus == RideRequestStatus.CANCELLED && isDriver && previousStatus == RideRequestStatus.APPROVED) {
            rides.push(savedRideRequest.getPassenger().getId(), "Sürücü yolculuğu iptal etti",
                    "Başka bir sürücü arayabilirsin.", "request-" + savedRideRequest.getId());
        }

        int awardedPoints = 0;
        if (nextStatus == RideRequestStatus.COMPLETED) {
            awardedPoints = points.award(savedRideRequest);
            referrals.onRideCompleted(savedRideRequest);
        }

        RideRequestResponseDTO response = views.of(savedRideRequest, user);
        response.setDriverRewardPointsAwarded(awardedPoints);

        DriverProfile driverProfile = people.driverProfile(savedRideRequest.getRouteOffer().getDriver().getId())
                .orElse(null);
        if (driverProfile != null) {
            response.setDriverRewardPointBalance(driverProfile.getRewardPointBalance());
        }
        return response;
    }

    @Transactional(noRollbackFor = ApiException.class)
    @Override
    public RideRequestResponseDTO boardWithPin(User driver, Long rideRequestId, String pin) {
        return boarding.withPin(driver, rideRequestId, pin);
    }

    @Transactional
    @Override
    public RideRequestResponseDTO board(User user, Long rideRequestId) {
        return boarding.bySelf(user, rideRequestId);
    }

    @Transactional
    @Override
    public RideRequestResponseDTO startWaiting(User driver, Long rideRequestId) {
        return boarding.startWaiting(driver, rideRequestId);
    }

    @Transactional
    @Override
    public RideRequestResponseDTO markNoShow(User driver, Long rideRequestId) {
        return boarding.markNoShow(driver, rideRequestId);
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

    private void ensureSubscriptionIfRequired(User user, ContextType context) {
        if (context != ContextType.COMPANY && subscriptions.activeUntil(user.getId()).isEmpty()) {
            throw new ForbiddenException("SUBSCRIPTION_REQUIRED", "Active subscription is required for individual ride requests");
        }
    }

    private static int normalizeRequestedSeats(Integer requestedSeats) {
        if (requestedSeats == null || requestedSeats <= 0) {
            return DEFAULT_REQUESTED_SEATS;
        }
        return requestedSeats;
    }

}
