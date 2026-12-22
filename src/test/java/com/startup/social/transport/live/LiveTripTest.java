package com.startup.social.transport.live;

import com.startup.social.config.FeatureFlags;
import com.startup.social.dto.RouteGeometryPointDTO;
import com.startup.social.dto.TripLocationDTO;
import com.startup.social.entity.RouteOffer;
import com.startup.social.entity.TripSession;
import com.startup.social.entity.TripSessionStatus;
import com.startup.social.entity.User;
import com.startup.social.feature.push.PushService;
import com.startup.social.transport.offer.RouteOffers;
import com.startup.social.transport.request.RideRequests;
import com.startup.social.transport.trip.Trips;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class LiveTripTest {

    private static final String DRIVER = "surucu@example.com";
    private static final long ON_BOARD = 11;
    private static final long WAITING = 12;

    private final Trips trips = mock(Trips.class);
    private final RouteOffers routes = mock(RouteOffers.class);
    private final RideRequests rides = mock(RideRequests.class);
    private final PushService pushes = mock(PushService.class);
    private final SimpMessagingTemplate messages = mock(SimpMessagingTemplate.class);
    private final Clock clock = mock(Clock.class);
    private final LiveTripService liveTrips = new LiveTripService(trips, routes, rides, pushes, messages, new FeatureFlags(), clock);
    private final TripSession trip = new TripSession();
    private final RouteOffer route = new RouteOffer();
    private Instant now = Instant.parse("2026-12-23T09:00:00Z");

    @BeforeEach
    void aCarOnAStraightRoadToTheNorth() {
        User driver = new User();
        driver.setEmail(DRIVER);
        route.setId(5L);
        route.setDriver(driver);
        route.setRoutingProvider("GOOGLE_ROUTES");
        trip.setRouteOffer(route);
        trip.setStatus(TripSessionStatus.STARTED);
        when(clock.instant()).thenAnswer(call -> now);
        when(trips.find(7L)).thenReturn(Optional.of(trip));
        when(routes.path(route)).thenReturn(List.of(point(38.40, 27.10), point(38.60, 27.10)));
        when(rides.approvedRiders(5L)).thenReturn(List.of(new RideRequests.Rider(1L, ON_BOARD, true, 38.41, 27.10),
                new RideRequests.Rider(2L, WAITING, false, 38.55, 27.10)));
        when(pushes.configured()).thenReturn(true);
    }

    @Test
    void everybodyHearsWhenTheDriverLeavesTheRoute() {
        assertFalse(drive(0, 38.45, 27.10).isOffRoute());
        assertFalse(drive(30, 38.45, 27.12).isOffRoute());
        assertFalse(drive(30, 38.45, 27.12).isOffRoute());
        assertTrue(drive(30, 38.45, 27.12).isOffRoute());
        drive(30, 38.45, 27.13);

        verify(pushes, times(1)).notifyUser(eq(ON_BOARD), anyString(), contains("112"), anyString(), anyString());
        verify(pushes, times(1)).notifyUser(eq(WAITING), anyString(), contains("gecikebilir"), anyString(), anyString());
    }

    @Test
    void aStraightLineIsNoRealRoad() {
        route.setRoutingProvider("LOCAL_ROUTE_FALLBACK");
        drive(0, 38.45, 27.10);
        for (int i = 0; i < 10; i++) {
            assertFalse(drive(30, 38.45, 27.20).isOffRoute());
        }
    }

    @Test
    void onlyTheWaitingPassengerHearsThatTheCarIsNearAndOnlyOnce() {
        drive(0, 38.50, 27.10);
        verify(pushes, never()).notifyUser(anyLong(), anyString(), anyString(), anyString(), anyString());
        drive(10, 38.546, 27.10);
        drive(10, 38.547, 27.10);
        verify(pushes, times(1)).notifyUser(eq(WAITING), eq("Sürücün yaklaşıyor"), anyString(), anyString(), anyString());
        verify(pushes, never()).notifyUser(eq(ON_BOARD), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void nobodyElseCanMoveTheCar() {
        liveTrips.moved("baskasi@example.com", 7L, location(38.45, 27.10));
        liveTrips.moved(DRIVER, 8L, location(38.45, 27.10));
        liveTrips.moved(DRIVER, 7L, location(Double.NaN, 27.10));
        trip.setStatus(TripSessionStatus.ENDED);
        liveTrips.moved(DRIVER, 7L, location(38.45, 27.10));
        verifyNoInteractions(messages);
        assertEquals(Optional.empty(), liveTrips.latest(7L));
    }

    @Test
    void anOldPositionIsUnknownAndLeavesTheMemory() {
        drive(0, 38.45, 27.10);
        assertEquals(38.45, liveTrips.latest(7L).orElseThrow().latitude());
        now = now.plus(Duration.ofMinutes(16));
        assertEquals(Optional.empty(), liveTrips.latest(7L));
        liveTrips.forgetOldTrips();
        now = now.minus(Duration.ofMinutes(16));
        assertEquals(Optional.empty(), liveTrips.latest(7L));
    }

    @Test
    void theClientCannotSetTheAlarmItself() {
        TripLocationDTO location = location(38.45, 27.10);
        location.setOffRoute(true);
        liveTrips.moved(DRIVER, 7L, location);
        verify(messages).convertAndSend(eq("/topic/trip/7/location"), any(TripLocationDTO.class));
        assertFalse(location.isOffRoute());
    }

    private TripLocationDTO drive(int seconds, double latitude, double longitude) {
        now = now.plusSeconds(seconds);
        TripLocationDTO location = location(latitude, longitude);
        liveTrips.moved(DRIVER, 7L, location);
        return location;
    }

    private static TripLocationDTO location(double latitude, double longitude) {
        TripLocationDTO location = new TripLocationDTO();
        location.setLatitude(latitude);
        location.setLongitude(longitude);
        return location;
    }

    private static RouteGeometryPointDTO point(double latitude, double longitude) {
        RouteGeometryPointDTO point = new RouteGeometryPointDTO();
        point.setLatitude(latitude);
        point.setLongitude(longitude);
        return point;
    }
}
