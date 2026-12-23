package com.startup.social.security;

import com.startup.social.entity.RouteOffer;
import com.startup.social.entity.TripSession;
import com.startup.social.entity.TripSessionStatus;
import com.startup.social.entity.User;
import com.startup.social.driver.Drivers;
import com.startup.social.repository.RideRequestRepository;
import com.startup.social.repository.TripSessionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TopicSubscriptionGuardTest {

    @Mock
    private TripSessionRepository tripSessionRepository;
    @Mock
    private RideRequestRepository rideRequestRepository;
    @Mock
    private Drivers drivers;
    @InjectMocks
    private TopicSubscriptionGuard guard;

    private TripSession activeTrip(String driverEmail) {
        User driver = new User();
        driver.setEmail(driverEmail);
        RouteOffer route = new RouteOffer();
        route.setId(5L);
        route.setDriver(driver);
        TripSession trip = new TripSession();
        trip.setId(9L);
        trip.setRouteOffer(route);
        trip.setStatus(TripSessionStatus.STARTED);
        return trip;
    }

    @Test
    void driverCanWatchOwnTrip() {
        when(tripSessionRepository.findById(9L)).thenReturn(Optional.of(activeTrip("driver@x.com")));
        assertTrue(guard.canSubscribe("DRIVER@x.com", "/topic/trip/9/location"));
    }

    @Test
    void strangerCannotWatchTripLocation() {
        when(tripSessionRepository.findById(9L)).thenReturn(Optional.of(activeTrip("driver@x.com")));
        when(rideRequestRepository.existsByRouteOffer_IdAndPassenger_EmailIgnoreCaseAndStatusIn(eq(5L), eq("eve@x.com"), any()))
                .thenReturn(false);
        assertFalse(guard.canSubscribe("eve@x.com", "/topic/trip/9/location"));
    }

    @Test
    void onlyAnAcceptedPassengerCanWatchTheTrip() {
        when(tripSessionRepository.findById(9L)).thenReturn(Optional.of(activeTrip("driver@x.com")));
        when(rideRequestRepository.existsByRouteOffer_IdAndPassenger_EmailIgnoreCaseAndStatusIn(eq(5L), eq("p@x.com"), eq(java.util.EnumSet.of(com.startup.social.entity.RideRequestStatus.APPROVED))))
                .thenReturn(true);
        assertTrue(guard.canSubscribe("p@x.com", "/topic/trip/9/location"));
    }

    @Test
    void onlyOwnerCanListenToDriverIntentChannel() {
        when(drivers.belongsTo(1L, "driver@x.com")).thenReturn(true);
        when(drivers.belongsTo(1L, "eve@x.com")).thenReturn(false);
        assertTrue(guard.canSubscribe("driver@x.com", "/topic/driver/1/passenger-intents"));
        assertFalse(guard.canSubscribe("eve@x.com", "/topic/driver/1/passenger-intents"));
    }

    @Test
    void unknownDestinationsAreDenied() {
        assertFalse(guard.canSubscribe("driver@x.com", "/topic/anything"));
        assertFalse(guard.canSubscribe("driver@x.com", "/topic/trip/abc/location"));
    }

    @Test
    void sendAllowedOnlyToTripLocationAppEndpoint() {
        assertTrue(guard.canSend("driver@x.com", "/app/trip/9/location"));
    }

    @Test
    void sendToBrokerTopicsIsDenied() {
        assertFalse(guard.canSend("eve@x.com", "/topic/driver/4/passenger-intents"));
        assertFalse(guard.canSend("eve@x.com", "/topic/trip/9/location"));
        assertFalse(guard.canSend("eve@x.com", "/queue/anything"));
        assertFalse(guard.canSend("eve@x.com", "/user/driver@x.com/queue/x"));
        assertFalse(guard.canSend("eve@x.com", "/app/unknown"));
        assertFalse(guard.canSend("eve@x.com", "/app/trip/9/location/../../x"));
        assertFalse(guard.canSend(null, "/app/trip/9/location"));
        assertFalse(guard.canSend("eve@x.com", null));
    }
}
