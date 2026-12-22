package com.startup.social.demo;

import com.startup.social.entity.ContextType;
import com.startup.social.entity.RideRequest;
import com.startup.social.entity.RideRequestStatus;
import com.startup.social.entity.RouteOffer;
import com.startup.social.entity.TripSession;
import com.startup.social.entity.TripSessionStatus;
import com.startup.social.entity.User;
import com.startup.social.entity.VirtualStop;
import com.startup.social.repository.RideRequestRepository;
import com.startup.social.repository.RouteOfferRepository;
import com.startup.social.repository.TripSessionRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Set;
import java.util.stream.Collectors;

/** Demo yolculuğu: 800 hattı sürücüsünün başlamış seferi ve onaylı bir yolcu. Her açılışta yenisi başlar. */
@Component
@ConditionalOnProperty(name = "app.seed.demo-data.enabled", havingValue = "true")
class DemoRide {

    private static final String ROUTE_800_PATH_JSON = """
            [
              {"latitude":38.607600,"longitude":27.070300},
              {"latitude":38.599100,"longitude":27.077500},
              {"latitude":38.544700,"longitude":27.070800},
              {"latitude":38.512400,"longitude":27.067900},
              {"latitude":38.493200,"longitude":27.057800},
              {"latitude":38.496200,"longitude":27.074200},
              {"latitude":38.490200,"longitude":27.083100},
              {"latitude":38.484700,"longitude":27.102600},
              {"latitude":38.484100,"longitude":27.112800},
              {"latitude":38.480800,"longitude":27.137200},
              {"latitude":38.464172,"longitude":27.162386},
              {"latitude":38.476600,"longitude":27.176800},
              {"latitude":38.471400,"longitude":27.216700},
              {"latitude":38.449085,"longitude":27.204824}
            ]
            """;

    private final RouteOfferRepository routes;
    private final RideRequestRepository rideRequests;
    private final TripSessionRepository trips;
    private final DemoStops demoStops;

    DemoRide(RouteOfferRepository routes, RideRequestRepository rideRequests, TripSessionRepository trips,
             DemoStops demoStops) {
        this.routes = routes;
        this.rideRequests = rideRequests;
        this.trips = trips;
        this.demoStops = demoStops;
    }

    /**
     * Demo hesapların önceki açılıştan kalan seferini ve açık taleplerini kapatır. Silmez: paylaşım linki ya da
     * puan o talebe bağlı olabilir ve silmek uygulamanın açılmasını engellerdi.
     */
    void closeOld(Collection<User> demoUsers) {
        Set<Long> ids = demoUsers.stream().map(User::getId).collect(Collectors.toSet());
        trips.findAllByStatusOrderByStartedAtDesc(TripSessionStatus.STARTED).stream()
                .filter(trip -> ids.contains(trip.getDriver().getId()))
                .forEach(trip -> {
                    trip.setStatus(TripSessionStatus.ENDED);
                    trip.setEndedAt(LocalDateTime.now());
                    rideRequests.findAllByRouteOfferId(trip.getRouteOffer().getId()).forEach(DemoRide::cancelIfOpen);
                });
        ids.forEach(id -> rideRequests.findAllByPassengerIdOrderByCreatedAtDesc(id).forEach(DemoRide::cancelIfOpen));
    }

    private static void cancelIfOpen(RideRequest request) {
        if (request.getStatus() == RideRequestStatus.PENDING || request.getStatus() == RideRequestStatus.APPROVED) {
            request.setStatus(RideRequestStatus.CANCELLED);
        }
    }

    void create(User driver, User passenger) {
        VirtualStop origin = demoStops.require("Menemen Gar");
        VirtualStop pickup = demoStops.require("Bayrakli Ust Gecit");
        VirtualStop destination = demoStops.require("Turkcell Merkez");

        RouteOffer route = new RouteOffer();
        route.setDriver(driver);
        route.setContext(ContextType.INDIVIDUAL);
        route.setDepartureTime(LocalDateTime.now().plusMinutes(45));
        route.setOriginStop(origin);
        route.setDestinationStop(destination);
        route.setAvailableSeats(4);
        route.setCompanyOnly(false);
        route.setNotes("800 test rotasi Menemen - Cigli - Anadolu - Bornova - Turkcell");
        route.setRoutePathJson(ROUTE_800_PATH_JSON);
        route.setRouteDistanceMeters(49_000);
        route.setRouteDurationSeconds(3_900);
        route.setRoutingProvider("seed-eshot-800");
        route.setRoutingComputedAt(LocalDateTime.now());
        routes.save(route);

        TripSession trip = new TripSession();
        trip.setRouteOffer(route);
        trip.setDriver(driver);
        trip.setStatus(TripSessionStatus.STARTED);
        trip.setStartedAt(LocalDateTime.now().minusMinutes(3));
        trips.save(trip);

        RideRequest rideRequest = new RideRequest();
        rideRequest.setRouteOffer(route);
        rideRequest.setPassenger(passenger);
        rideRequest.setContext(route.getContext());
        rideRequest.setOriginStop(pickup);
        rideRequest.setDestinationStop(destination);
        rideRequest.setRequestedSeats(1);
        rideRequest.setRequestedPickupLatitude(pickup.getLatitude());
        rideRequest.setRequestedPickupLongitude(pickup.getLongitude());
        rideRequest.setRequestedDestinationLatitude(destination.getLatitude());
        rideRequest.setRequestedDestinationLongitude(destination.getLongitude());
        rideRequest.setPickupWalkMeters(0);
        rideRequest.setDestinationWalkMeters(0);
        rideRequest.setPickupRouteOffsetMeters(36_500);
        rideRequest.setDropoffRouteOffsetMeters(49_000);
        rideRequest.setMatchQuality("EXCELLENT");
        rideRequest.setMatchProvider("seed-eshot-800");
        rideRequest.setStatus(RideRequestStatus.APPROVED);
        rideRequest.setCreatedAt(LocalDateTime.now().minusMinutes(2));
        rideRequests.save(rideRequest);
    }
}
