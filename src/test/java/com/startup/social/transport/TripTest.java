package com.startup.social.transport;

import com.startup.social.service.PassengerIntentService;
import com.startup.social.service.DriverPointService;
import com.startup.social.transport.road.RouteGeometryService;
import com.startup.social.transport.road.RouteGeometryResult;
import com.startup.social.transport.road.RoadSnapService;
import tools.jackson.databind.ObjectMapper;
import com.startup.social.dto.RouteOfferResponseDTO;
import com.startup.social.dto.StopSuggestionRequestDTO;
import com.startup.social.dto.TripSessionResponseDTO;
import com.startup.social.dto.VirtualStopResponseDTO;
import com.startup.social.entity.ContextType;
import com.startup.social.entity.DriverApplicationStatus;
import com.startup.social.entity.DriverProfile;
import com.startup.social.entity.RouteOffer;
import com.startup.social.entity.StopType;
import com.startup.social.entity.TripSession;
import com.startup.social.entity.TripSessionStatus;
import com.startup.social.entity.User;
import com.startup.social.entity.VirtualStop;
import com.startup.social.repository.CompanyMembershipRepository;
import com.startup.social.repository.DriverProfileRepository;
import com.startup.social.repository.EventRepository;
import com.startup.social.repository.RideRequestRepository;
import com.startup.social.repository.RouteOfferRepository;
import com.startup.social.repository.StopSuggestionRepository;
import com.startup.social.repository.SubscriptionRepository;
import com.startup.social.repository.TripSessionRepository;
import com.startup.social.repository.VirtualStopRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TripTest {

    @Mock
    private VirtualStopRepository virtualStopRepository;

    @Mock
    private StopSuggestionRepository stopSuggestionRepository;

    @Mock
    private RouteOfferRepository routeOfferRepository;

    @Mock
    private RideRequestRepository rideRequestRepository;

    @Mock
    private DriverProfileRepository driverProfileRepository;

    @Mock
    private CompanyMembershipRepository companyMembershipRepository;

    @Mock
    private EventRepository eventRepository;

    @Mock
    private SubscriptionRepository subscriptionRepository;

    @Mock
    private TripSessionRepository tripSessionRepository;

    @Mock
    private DriverPointService driverPointService;

    @Mock
    private RouteGeometryService routeGeometryService;

    @Mock
    private RoadSnapService roadSnapService;

    @Mock
    private ObjectMapper objectMapper;

    @Mock
    private PassengerIntentService passengerIntentService;

    @InjectMocks
    private TransportModules transport;

    @Test
    void startTrip_createsStartedSessionForDriverRoute() {
        User driver = buildUser(7L, "Aktif Surucu");
        DriverProfile profile = new DriverProfile();
        profile.setUser(driver);
        profile.setStatus(DriverApplicationStatus.APPROVED);

        RouteOffer routeOffer = buildRoute(41L, driver);

        when(driverProfileRepository.findByUserId(driver.getId())).thenReturn(Optional.of(profile));
        when(routeOfferRepository.findByIdForUpdate(routeOffer.getId())).thenReturn(Optional.of(routeOffer));
        when(tripSessionRepository.findFirstByRouteOffer_IdAndStatusOrderByStartedAtDesc(routeOffer.getId(), TripSessionStatus.STARTED))
                .thenReturn(Optional.empty());
        when(tripSessionRepository.findFirstByDriver_IdAndStatusOrderByStartedAtDesc(driver.getId(), TripSessionStatus.STARTED))
                .thenReturn(Optional.empty());
        when(tripSessionRepository.save(any(TripSession.class))).thenAnswer(invocation -> {
            TripSession tripSession = invocation.getArgument(0);
            tripSession.setId(501L);
            return tripSession;
        });

        // ensureRouteGeometry, mock'lu ObjectMapper yuzunden route path'i <2 gorup geometriyi
        // yeniden hesaplatir; geometri servisi stub'lanmazsa applyRouteGeometry null'a girip NPE atar.
        when(routeGeometryService.computeRoute(any(VirtualStop.class), any(VirtualStop.class), any()))
                .thenReturn(new RouteGeometryResult("encoded-route", List.of(), 1_000, 120, "TEST"));

        TripSessionResponseDTO response = transport.trips.start(driver, routeOffer.getId());

        assertEquals(501L, response.getId());
        assertEquals(routeOffer.getId(), response.getRouteOfferId());
        assertEquals("STARTED", response.getStatus());
        assertEquals(driver.getId(), response.getDriverId());
        assertNotNull(response.getStartedAt());
    }

    @Test
    void listRouteOffers_activeOnlyReturnsOnlyStartedTrips() {
        User viewer = buildUser(88L, "Yolcu");
        User activeDriver = buildUser(7L, "Aktif Surucu");
        User inactiveDriver = buildUser(8L, "Pasif Surucu");
        approveDrivers(activeDriver, inactiveDriver);

        RouteOffer activeRoute = buildRoute(41L, activeDriver);
        RouteOffer inactiveRoute = buildRoute(42L, inactiveDriver);

        TripSession activeTrip = new TripSession();
        activeTrip.setId(900L);
        activeTrip.setRouteOffer(activeRoute);
        activeTrip.setDriver(activeDriver);
        activeTrip.setStatus(TripSessionStatus.STARTED);
        activeTrip.setStartedAt(LocalDateTime.of(2026, 4, 25, 9, 0));

        when(companyMembershipRepository.findFirstByUserIdAndActiveTrue(viewer.getId())).thenReturn(Optional.empty());
        when(routeOfferRepository.findAllByOrderByDepartureTimeAsc()).thenReturn(List.of(activeRoute, inactiveRoute));
        when(tripSessionRepository.findAllByRouteOffer_IdInAndStatus(List.of(41L, 42L), TripSessionStatus.STARTED))
                .thenReturn(List.of(activeTrip));

        when(routeGeometryService.computeRoute(any(VirtualStop.class), any(VirtualStop.class), any()))
                .thenReturn(new RouteGeometryResult("encoded-route", List.of(), 1_000, 120, "TEST"));

        List<RouteOfferResponseDTO> response = transport.offers.list(
                ContextType.INDIVIDUAL,
                viewer,
                true
        );

        assertEquals(1, response.size());
        assertEquals(41L, response.getFirst().getId());
        assertTrue(response.getFirst().isActiveForPassengers());
        assertEquals(900L, response.getFirst().getActiveTripId());
    }

    @Test
    void createStopSuggestion_createsActiveTemporaryVirtualStop() {
        User passenger = buildUser(55L, "Durak Yolcusu");
        User driver = buildUser(7L, "Aktif Surucu");
        RouteOffer route = buildRoute(41L, driver);

        StopSuggestionRequestDTO request = new StopSuggestionRequestDTO();
        request.setName("Yeni Sanal Durak");
        request.setLatitude(38.4701);
        request.setLongitude(27.1661);
        request.setRouteOfferId(route.getId());
        request.setReason("Yola yakin");

        when(routeOfferRepository.findById(route.getId())).thenReturn(Optional.of(route));
        when(virtualStopRepository.save(any(VirtualStop.class))).thenAnswer(invocation -> {
            VirtualStop stop = invocation.getArgument(0);
            stop.setId(321L);
            return stop;
        });

        VirtualStopResponseDTO response = transport.matches.suggestStop(passenger, request);

        ArgumentCaptor<VirtualStop> stopCaptor = ArgumentCaptor.forClass(VirtualStop.class);
        verify(virtualStopRepository).save(stopCaptor.capture());
        VirtualStop savedStop = stopCaptor.getValue();

        assertEquals(321L, response.getId());
        assertTrue(response.isActive());
        assertTrue(response.isTemporaryStop());
        assertEquals(passenger.getId(), response.getCreatedByUserId());
        assertEquals(StopType.PUBLIC.name(), response.getStopType());
        assertNull(savedStop.getCompany());
    }

    @Test
    void listRouteOffers_doesNotRequireDestinationGeometryClassificationAfterMapReset() {
        User viewer = buildUser(88L, "Yolcu");
        User driver = buildUser(7L, "Aktif Surucu");
        approveDrivers(driver);
        RouteOffer route = buildRoute(41L, driver);

        when(companyMembershipRepository.findFirstByUserIdAndActiveTrue(viewer.getId())).thenReturn(Optional.empty());
        when(routeOfferRepository.findAllByOrderByDepartureTimeAsc()).thenReturn(List.of(route));
        when(tripSessionRepository.findAllByRouteOffer_IdInAndStatus(List.of(41L), TripSessionStatus.STARTED))
                .thenReturn(List.of());

        when(routeGeometryService.computeRoute(any(VirtualStop.class), any(VirtualStop.class), any()))
                .thenReturn(new RouteGeometryResult("encoded-route", List.of(), 1_000, 120, "TEST"));

        List<RouteOfferResponseDTO> response = transport.offers.list(
                ContextType.INDIVIDUAL,
                viewer,
                false
        );

        assertEquals(1, response.size());
        assertEquals(41L, response.getFirst().getId());
    }

    private User buildUser(Long id, String fullName) {
        User user = new User();
        user.setId(id);
        user.setFullName(fullName);
        return user;
    }

    private RouteOffer buildRoute(Long id, User driver) {
        VirtualStop originStop = new VirtualStop();
        originStop.setId(id * 10);
        originStop.setName("Origin " + id);
        originStop.setStopType(StopType.PUBLIC);
        originStop.setLatitude(38.4700);
        originStop.setLongitude(27.1600);
        originStop.setRadiusMeters(150);
        originStop.setActive(true);

        VirtualStop destinationStop = new VirtualStop();
        destinationStop.setId((id * 10) + 1);
        destinationStop.setName("Destination " + id);
        destinationStop.setStopType(StopType.PUBLIC);
        destinationStop.setLatitude(38.4800);
        destinationStop.setLongitude(27.1700);
        destinationStop.setRadiusMeters(150);
        destinationStop.setActive(true);

        RouteOffer routeOffer = new RouteOffer();
        routeOffer.setId(id);
        routeOffer.setDriver(driver);
        routeOffer.setContext(ContextType.INDIVIDUAL);
        routeOffer.setOriginStop(originStop);
        routeOffer.setDestinationStop(destinationStop);
        routeOffer.setAvailableSeats(3);
        routeOffer.setDepartureTime(LocalDateTime.of(2026, 4, 25, 8, 0));
        routeOffer.setRouteEncodedPolyline("encoded-route-" + id);
        routeOffer.setRoutingProvider("GOOGLE_ROUTES");
        return routeOffer;
    }

    /** Verilen sürücüleri ONAYLI profil olarak tanit (onayli-sürücü filtresi icin). */
    private void approveDrivers(User... drivers) {
        java.util.List<com.startup.social.entity.DriverProfile> profiles = new java.util.ArrayList<>();
        for (User driver : drivers) {
            com.startup.social.entity.DriverProfile profile = new com.startup.social.entity.DriverProfile();
            profile.setUser(driver);
            profile.setStatus(com.startup.social.entity.DriverApplicationStatus.APPROVED);
            profiles.add(profile);
        }
        org.mockito.Mockito.lenient()
                .when(driverProfileRepository.findAllByUser_IdIn(org.mockito.ArgumentMatchers.anyCollection()))
                .thenReturn(profiles);
    }
}
