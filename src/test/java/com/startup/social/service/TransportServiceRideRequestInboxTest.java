package com.startup.social.service;

import com.startup.social.transport.road.RouteGeometryService;
import com.startup.social.transport.road.RouteGeometryResult;
import com.startup.social.transport.road.RoadSnapService;
import tools.jackson.databind.ObjectMapper;
import com.startup.social.dto.RideRequestResponseDTO;
import com.startup.social.entity.ContextType;
import com.startup.social.entity.DriverApplicationStatus;
import com.startup.social.entity.DriverProfile;
import com.startup.social.entity.RideRequest;
import com.startup.social.entity.RideRequestStatus;
import com.startup.social.entity.RouteOffer;
import com.startup.social.entity.StopType;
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
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TransportServiceRideRequestInboxTest {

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

    @InjectMocks
    private TransportService transportService;

    @Test
    void listRelevantRideRequests_returnsDriverInboxForApprovedDrivers() {
        User driver = buildUser(21L, "Demo Surucu");
        User passenger = buildUser(34L, "Demo Yolcu");
        DriverProfile approvedProfile = buildDriverProfile(driver, DriverApplicationStatus.APPROVED, 17);

        VirtualStop routeOrigin = buildStop(1L, "Kadikoy Rihtim", 40.9927, 29.0277);
        VirtualStop requestOrigin = buildStop(2L, "Ayrilik Cesmesi", 41.0050, 29.0222);
        VirtualStop requestDestination = buildStop(3L, "Zincirlikuyu", 41.0300, 29.0110);
        VirtualStop routeDestination = buildStop(4L, "Besiktas Iskele", 41.0422, 29.0055);

        RouteOffer routeOffer = buildRouteOffer(90L, driver, routeOrigin, routeDestination);
        routeOffer.setDepartureTime(LocalDateTime.of(2026, 4, 24, 18, 15));

        RideRequest rideRequest = buildRideRequest(
                501L,
                routeOffer,
                passenger,
                requestOrigin,
                requestDestination,
                RideRequestStatus.PENDING,
                LocalDateTime.of(2026, 4, 23, 10, 30)
        );

        when(driverProfileRepository.findByUserId(driver.getId())).thenReturn(Optional.of(approvedProfile));
        when(rideRequestRepository.findAllByRouteOffer_Driver_IdOrderByCreatedAtDesc(driver.getId()))
                .thenReturn(List.of(rideRequest));

        List<RideRequestResponseDTO> response = transportService.listRelevantRideRequests(driver);

        assertEquals(1, response.size());
        RideRequestResponseDTO dto = response.getFirst();
        assertEquals(501L, dto.getId());
        assertEquals(90L, dto.getRouteOfferId());
        assertEquals("INDIVIDUAL", dto.getRouteContext());
        assertEquals(driver.getId(), dto.getDriverId());
        assertEquals(driver.getFullName(), dto.getDriverName());
        assertEquals(passenger.getId(), dto.getPassengerId());
        assertEquals(passenger.getFullName(), dto.getPassengerName());
        assertEquals(requestOrigin.getId(), dto.getOriginStopId());
        assertEquals(requestOrigin.getName(), dto.getOriginStopName());
        assertEquals(requestDestination.getId(), dto.getDestinationStopId());
        assertEquals(requestDestination.getName(), dto.getDestinationStopName());
        assertEquals(routeOrigin.getId(), dto.getRouteOriginStopId());
        assertEquals(routeOrigin.getName(), dto.getRouteOriginStopName());
        assertEquals(routeOrigin.getLatitude(), dto.getRouteOriginLatitude());
        assertEquals(routeDestination.getId(), dto.getRouteDestinationStopId());
        assertEquals(routeDestination.getLongitude(), dto.getRouteDestinationLongitude());
        assertEquals(LocalDateTime.of(2026, 4, 23, 10, 30), dto.getCreatedAt());
        assertEquals(LocalDateTime.of(2026, 4, 24, 18, 15), dto.getRouteDepartureTime());
        assertNull(dto.getCompanyName());

        verify(rideRequestRepository, never()).findAllByPassengerIdOrderByCreatedAtDesc(anyLong());
    }

    @Test
    void listRelevantRideRequests_returnsPassengerRequestsWhenCurrentUserIsNotApprovedDriver() {
        User driver = buildUser(21L, "Demo Surucu");
        User passenger = buildUser(34L, "Demo Yolcu");

        VirtualStop routeOrigin = buildStop(11L, "Maslak Pickup", 41.1118, 29.0218);
        VirtualStop requestOrigin = buildStop(12L, "Ornek Sirket Genel Merkez", 41.1106, 29.0192);
        VirtualStop requestDestination = buildStop(13L, "Townhall Salonu", 41.1098, 29.0189);
        VirtualStop routeDestination = buildStop(14L, "Townhall Salonu", 41.1098, 29.0189);

        RouteOffer routeOffer = buildRouteOffer(91L, driver, routeOrigin, routeDestination);
        routeOffer.setContext(ContextType.COMPANY);

        RideRequest rideRequest = buildRideRequest(
                601L,
                routeOffer,
                passenger,
                requestOrigin,
                requestDestination,
                RideRequestStatus.APPROVED,
                LocalDateTime.of(2026, 4, 23, 9, 45)
        );

        when(driverProfileRepository.findByUserId(passenger.getId())).thenReturn(Optional.empty());
        when(rideRequestRepository.findAllByPassengerIdOrderByCreatedAtDesc(passenger.getId()))
                .thenReturn(List.of(rideRequest));

        List<RideRequestResponseDTO> response = transportService.listRelevantRideRequests(passenger);

        assertEquals(1, response.size());
        RideRequestResponseDTO dto = response.getFirst();
        assertEquals(601L, dto.getId());
        assertEquals("COMPANY", dto.getRouteContext());
        assertEquals(driver.getId(), dto.getDriverId());
        assertEquals(passenger.getId(), dto.getPassengerId());
        assertEquals("APPROVED", dto.getStatus());
        assertEquals(rideRequest.getRequestedSeats(), dto.getRequestedSeats());
        assertEquals(requestOrigin.getName(), dto.getOriginStopName());
        assertEquals(routeOrigin.getName(), dto.getRouteOriginStopName());

        verify(rideRequestRepository, never()).findAllByRouteOffer_Driver_IdOrderByCreatedAtDesc(anyLong());
    }

    @Test
    void updateRideRequestStatus_returnsEnrichedApprovalPayload() {
        User driver = buildUser(21L, "Demo Surucu");
        User passenger = buildUser(34L, "Demo Yolcu");
        DriverProfile driverProfile = buildDriverProfile(driver, DriverApplicationStatus.APPROVED, 42);

        VirtualStop routeOrigin = buildStop(1L, "Kadikoy Rihtim", 40.9927, 29.0277);
        VirtualStop requestOrigin = buildStop(2L, "Ayrilik Cesmesi", 41.0050, 29.0222);
        VirtualStop requestDestination = buildStop(3L, "Zincirlikuyu", 41.0300, 29.0110);
        VirtualStop routeDestination = buildStop(4L, "Besiktas Iskele", 41.0422, 29.0055);

        RouteOffer routeOffer = buildRouteOffer(90L, driver, routeOrigin, routeDestination);
        routeOffer.setDepartureTime(LocalDateTime.of(2026, 4, 24, 18, 15));

        RideRequest rideRequest = buildRideRequest(
                777L,
                routeOffer,
                passenger,
                requestOrigin,
                requestDestination,
                RideRequestStatus.PENDING,
                LocalDateTime.of(2026, 4, 23, 8, 0)
        );

        when(rideRequestRepository.findById(rideRequest.getId())).thenReturn(Optional.of(rideRequest));
        when(rideRequestRepository.save(any(RideRequest.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(driverProfileRepository.findByUserId(driver.getId())).thenReturn(Optional.of(driverProfile));
        // APPROVED gecisi rotanin geometrisini yeniden hesaplatir (refreshRouteGeometryWithApprovedStops);
        // geometri servisi stub'lanmazsa applyRouteGeometry null sonuca girip NPE atar.
        when(routeGeometryService.computeRoute(any(VirtualStop.class), any(VirtualStop.class), any()))
                .thenReturn(new RouteGeometryResult("encoded-route", List.of(), 1_000, 120, "TEST"));

        RideRequestResponseDTO response = transportService.updateRideRequestStatus(
                driver,
                rideRequest.getId(),
                RideRequestStatus.APPROVED
        );

        assertEquals("APPROVED", response.getStatus());
        assertEquals(90L, response.getRouteOfferId());
        assertEquals("INDIVIDUAL", response.getRouteContext());
        assertEquals(driver.getId(), response.getDriverId());
        assertEquals(passenger.getId(), response.getPassengerId());
        assertEquals(requestOrigin.getId(), response.getOriginStopId());
        assertEquals(requestDestination.getId(), response.getDestinationStopId());
        assertEquals(routeOrigin.getId(), response.getRouteOriginStopId());
        assertEquals(routeDestination.getId(), response.getRouteDestinationStopId());
        assertEquals(LocalDateTime.of(2026, 4, 23, 8, 0), response.getCreatedAt());
        assertEquals(42, response.getDriverRewardPointBalance());
        assertEquals(0, response.getDriverRewardPointsAwarded());

        verify(driverPointService, never()).awardPointsForCompletedRide(any(RideRequest.class));
    }

    private User buildUser(Long id, String fullName) {
        User user = new User();
        user.setId(id);
        user.setFullName(fullName);
        return user;
    }

    private DriverProfile buildDriverProfile(User user,
                                             DriverApplicationStatus status,
                                             int rewardPointBalance) {
        DriverProfile driverProfile = new DriverProfile();
        driverProfile.setUser(user);
        driverProfile.setStatus(status);
        driverProfile.setRewardPointBalance(rewardPointBalance);
        return driverProfile;
    }

    private RouteOffer buildRouteOffer(Long id,
                                       User driver,
                                       VirtualStop originStop,
                                       VirtualStop destinationStop) {
        RouteOffer routeOffer = new RouteOffer();
        routeOffer.setId(id);
        routeOffer.setDriver(driver);
        routeOffer.setContext(ContextType.INDIVIDUAL);
        routeOffer.setOriginStop(originStop);
        routeOffer.setDestinationStop(destinationStop);
        routeOffer.setAvailableSeats(3);
        return routeOffer;
    }

    private RideRequest buildRideRequest(Long id,
                                         RouteOffer routeOffer,
                                         User passenger,
                                         VirtualStop originStop,
                                         VirtualStop destinationStop,
                                         RideRequestStatus status,
                                         LocalDateTime createdAt) {
        RideRequest rideRequest = new RideRequest();
        rideRequest.setId(id);
        rideRequest.setRouteOffer(routeOffer);
        rideRequest.setPassenger(passenger);
        rideRequest.setContext(routeOffer.getContext());
        rideRequest.setOriginStop(originStop);
        rideRequest.setDestinationStop(destinationStop);
        rideRequest.setRequestedSeats(1);
        rideRequest.setStatus(status);
        rideRequest.setCreatedAt(createdAt);
        return rideRequest;
    }

    private VirtualStop buildStop(Long id, String name, double latitude, double longitude) {
        VirtualStop stop = new VirtualStop();
        stop.setId(id);
        stop.setName(name);
        stop.setStopType(StopType.PUBLIC);
        stop.setLatitude(latitude);
        stop.setLongitude(longitude);
        stop.setRadiusMeters(150);
        stop.setActive(true);
        return stop;
    }
}
