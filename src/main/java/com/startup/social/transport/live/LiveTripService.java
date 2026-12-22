package com.startup.social.transport.live;

import com.startup.social.config.FeatureFlags;
import com.startup.social.dto.RouteGeometryPointDTO;
import com.startup.social.dto.TripLocationDTO;
import com.startup.social.entity.RouteOffer;
import com.startup.social.entity.TripSession;
import com.startup.social.entity.TripSessionStatus;
import com.startup.social.feature.push.PushService;
import com.startup.social.transport.offer.RouteOffers;
import com.startup.social.transport.request.RideRequests;
import com.startup.social.transport.road.RoutePolylineMatcher;
import com.startup.social.transport.trip.Trips;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Service
class LiveTripService implements LiveTrips {

    /** Şehir içinde yaklaşık iki dakika. */
    private static final double APPROACH_METERS = 700;
    private static final Duration STALE = Duration.ofMinutes(15);
    /** Google yokken yol düz bir çizgidir; gerçek yol ondan hep uzaktır. */
    private static final String STRAIGHT_LINE = "LOCAL_ROUTE_FALLBACK";

    /** Süren bir seferin belleği. Alanlarına yalnızca bu nesne kilitliyken dokunulur. */
    private static final class Live {
        private final RouteWatch watch = new RouteWatch();
        private final Set<Long> toldApproaching = new HashSet<>();
        private volatile LiveLocation latest;
        private LocalDateTime pathComputedAt;
        private List<RouteGeometryPointDTO> path = List.of();
    }

    private final Trips trips;
    private final RouteOffers routes;
    private final RideRequests rides;
    private final PushService pushes;
    private final SimpMessagingTemplate messages;
    private final FeatureFlags features;
    private final Clock clock;
    private final Map<Long, Live> live = new ConcurrentHashMap<>();

    LiveTripService(Trips trips, RouteOffers routes, RideRequests rides, PushService pushes, SimpMessagingTemplate messages,
                    FeatureFlags features, Clock clock) {
        this.trips = trips;
        this.routes = routes;
        this.rides = rides;
        this.pushes = pushes;
        this.messages = messages;
        this.features = features;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public void moved(String driverEmail, Long tripId, TripLocationDTO location) {
        TripSession trip = trips.find(tripId).orElse(null);
        if (driverEmail == null || trip == null || trip.getStatus() != TripSessionStatus.STARTED
                || !driverEmail.equalsIgnoreCase(trip.getRouteOffer().getDriver().getEmail()) || !onEarth(location)) {
            return;
        }
        Live state = live.computeIfAbsent(tripId, id -> new Live());
        synchronized (state) {
            Instant now = clock.instant();
            state.latest = new LiveLocation(location.getLatitude(), location.getLongitude(), now);
            boolean justLeft = watchRoute(state, trip.getRouteOffer(), location, now);
            // Yolcu sorgusu yalnızca haber verilebilecekse
            if (justLeft || pushes.configured()) {
                tellRiders(state, trip.getRouteOffer().getId(), location, justLeft);
            }
            location.setTripId(tripId);
            location.setOffRoute(state.watch.offRoute());
        }
        messages.convertAndSend("/topic/trip/" + tripId + "/location", location);
    }

    @Override
    public Optional<LiveLocation> latest(Long tripId) {
        return Optional.ofNullable(live.get(tripId)).map(state -> state.latest).filter(this::fresh);
    }

    /** Biten seferlerin konumu bellekte kalmasın. */
    @Scheduled(fixedDelay = 5 * 60_000)
    void forgetOldTrips() {
        live.values().removeIf(state -> state.latest != null && !fresh(state.latest));
    }

    private boolean watchRoute(Live state, RouteOffer route, TripLocationDTO location, Instant now) {
        if (!features.isEnabled("route-deviation") || STRAIGHT_LINE.equals(route.getRoutingProvider())) {
            return false;
        }
        // Yol, yolcu eklenince yeniden çizilir; her konumda yeniden okumak gereksiz.
        if (state.path.isEmpty() || !Objects.equals(state.pathComputedAt, route.getRoutingComputedAt())) {
            state.path = routes.path(route);
            state.pathComputedAt = route.getRoutingComputedAt();
        }
        if (state.path.size() < 2) {
            return false;
        }
        int meters = RoutePolylineMatcher.findNearestPoint(state.path, location.getLatitude(), location.getLongitude()).distanceMeters();
        return state.watch.update(meters, now);
    }

    private void tellRiders(Live state, Long routeOfferId, TripLocationDTO location, boolean justLeft) {
        for (RideRequests.Rider rider : rides.approvedRiders(routeOfferId)) {
            if (justLeft) {
                pushes.notifyUser(rider.userId(), "Sürücü yoldan ayrıldı", rider.onBoard()
                        ? "Araç planlanan yoldan uzaklaştı. Bir sorun varsa uygulamadan yolculuğunu paylaş ya da 112'yi ara."
                        : "Sürücün planlanan yolda değil, gecikebilir. Yerini haritadan izleyebilirsin.", "/transport", "off-route-" + rider.rideId());
            }
            boolean near = !rider.onBoard() && RoutePolylineMatcher.distanceMeters(location.getLatitude(), location.getLongitude(),
                    rider.pickupLatitude(), rider.pickupLongitude()) <= APPROACH_METERS;
            if (near && state.toldApproaching.add(rider.rideId())) {
                pushes.notifyUser(rider.userId(), "Sürücün yaklaşıyor", "Yaklaşık 2 dakika içinde biniş noktasında. Durağa çık.",
                        "/transport", "approach-" + rider.rideId());
            }
        }
    }

    private boolean fresh(LiveLocation location) {
        return location.at().isAfter(clock.instant().minus(STALE));
    }

    private static boolean onEarth(TripLocationDTO location) {
        return Math.abs(location.getLatitude()) <= 90 && Math.abs(location.getLongitude()) <= 180; // NaN da elenir
    }
}
