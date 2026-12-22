package com.startup.social.transport;

import com.startup.social.service.PassengerIntentService;
import com.startup.social.service.DriverPointService;
import com.startup.social.transport.road.RouteGeometryService;
import com.startup.social.transport.road.RouteGeometryResult;
import com.startup.social.transport.road.RoadSnapService;
import com.startup.social.transport.road.RoadSnapResult;
import tools.jackson.databind.ObjectMapper;
import com.startup.social.dto.RideRequestCreateRequestDTO;
import com.startup.social.dto.RideRequestResponseDTO;
import com.startup.social.dto.RouteCandidateRequestDTO;
import com.startup.social.dto.RouteCandidateResponseDTO;
import com.startup.social.dto.RouteGeometryPointDTO;
import com.startup.social.dto.RouteMatchRequestDTO;
import com.startup.social.dto.RouteMatchResponseDTO;
import com.startup.social.dto.RouteOfferRequestDTO;
import com.startup.social.dto.RouteOfferResponseDTO;
import com.startup.social.entity.ContextType;
import com.startup.social.entity.DriverApplicationStatus;
import com.startup.social.entity.DriverProfile;
import com.startup.social.entity.RideRequest;
import com.startup.social.entity.RouteOffer;
import com.startup.social.entity.StopType;
import com.startup.social.entity.Subscription;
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
import com.startup.social.exception.ConflictException;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RouteOfferTest {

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
    void createRouteOffer_persistsCleanRouteAndReturnsCoreFields() throws Exception {
        User driver = buildUser(21L, "Demo Surucu");
        DriverProfile driverProfile = buildApprovedDriver(driver);
        VirtualStop originStop = buildStop(1L, "Kadikoy Rihtim", 40.9927, 29.0277, 150);
        VirtualStop destinationStop = buildStop(2L, "Besiktas Iskele", 41.0422, 29.0055, 150);

        RouteOfferRequestDTO request = new RouteOfferRequestDTO();
        request.setContext("INDIVIDUAL");
        request.setOriginStopId(originStop.getId());
        request.setDestinationStopId(destinationStop.getId());
        request.setDepartureTime(LocalDateTime.now().plusHours(2));
        request.setAvailableSeats(3);
        request.setCompanyOnly(false);
        request.setNotes("Aksam rotasi");

        when(driverProfileRepository.findByUserId(driver.getId())).thenReturn(Optional.of(driverProfile));
        when(companyMembershipRepository.findFirstByUserIdAndActiveTrue(driver.getId())).thenReturn(Optional.empty());
        when(virtualStopRepository.findById(originStop.getId())).thenReturn(Optional.of(originStop));
        when(virtualStopRepository.findById(destinationStop.getId())).thenReturn(Optional.of(destinationStop));
        when(routeOfferRepository.findFirstByDriver_IdAndContextAndOriginStop_IdAndDestinationStop_IdOrderByDepartureTimeDesc(
                driver.getId(),
                ContextType.INDIVIDUAL,
                originStop.getId(),
                destinationStop.getId()
        )).thenReturn(Optional.empty());
        RouteGeometryResult routeGeometry = new RouteGeometryResult(
                "encoded-route",
                List.of(new RouteGeometryPointDTO(40.9927, 29.0277), new RouteGeometryPointDTO(41.0422, 29.0055)),
                12_400,
                1_560,
                "GOOGLE_ROUTES"
        );
        when(routeGeometryService.computeRoute(originStop, destinationStop, List.of())).thenReturn(routeGeometry);
        when(objectMapper.writeValueAsString(routeGeometry.routePath())).thenReturn("[{\"latitude\":40.9927,\"longitude\":29.0277}]");
        when(routeOfferRepository.save(any(RouteOffer.class))).thenAnswer(invocation -> {
            RouteOffer routeOffer = invocation.getArgument(0);
            routeOffer.setId(77L);
            return routeOffer;
        });

        RouteOfferResponseDTO response = transport.offers.create(driver, request);

        ArgumentCaptor<RouteOffer> routeOfferCaptor = ArgumentCaptor.forClass(RouteOffer.class);
        org.mockito.Mockito.verify(routeOfferRepository).save(routeOfferCaptor.capture());
        RouteOffer savedRouteOffer = routeOfferCaptor.getValue();

        assertEquals(driver, savedRouteOffer.getDriver());
        assertEquals(ContextType.INDIVIDUAL, savedRouteOffer.getContext());
        assertEquals(originStop, savedRouteOffer.getOriginStop());
        assertEquals(destinationStop, savedRouteOffer.getDestinationStop());
        assertEquals("Aksam rotasi", savedRouteOffer.getNotes());
        assertEquals("encoded-route", savedRouteOffer.getRouteEncodedPolyline());
        assertEquals(12_400, savedRouteOffer.getRouteDistanceMeters());
        assertEquals(1_560, savedRouteOffer.getRouteDurationSeconds());
        assertEquals("GOOGLE_ROUTES", savedRouteOffer.getRoutingProvider());
        assertEquals(77L, response.getId());
        assertEquals(21L, response.getDriverId());
        assertEquals("Kadikoy Rihtim", response.getOriginStopName());
        assertEquals("Besiktas Iskele", response.getDestinationStopName());
        assertEquals("encoded-route", response.getRouteEncodedPolyline());
    }

    @Test
    void createRouteOffer_updatesExistingDriverRouteForSameStopPair() throws Exception {
        User driver = buildUser(21L, "Demo Surucu");
        DriverProfile driverProfile = buildApprovedDriver(driver);
        VirtualStop originStop = buildStop(1L, "Naldoken Merkez", 38.4766, 27.1768, 150);
        VirtualStop destinationStop = buildStop(2L, "Bornova Kampus", 38.4682, 27.2164, 150);

        RouteOffer existingRoute = new RouteOffer();
        existingRoute.setId(88L);
        existingRoute.setDriver(driver);
        existingRoute.setContext(ContextType.INDIVIDUAL);
        existingRoute.setOriginStop(originStop);
        existingRoute.setDestinationStop(destinationStop);

        RouteOfferRequestDTO request = new RouteOfferRequestDTO();
        request.setContext("INDIVIDUAL");
        request.setOriginStopId(originStop.getId());
        request.setDestinationStopId(destinationStop.getId());
        request.setDepartureTime(LocalDateTime.now().plusHours(1));
        request.setAvailableSeats(2);
        request.setCompanyOnly(false);
        request.setNotes("Guncel gidis rotasi");

        when(driverProfileRepository.findByUserId(driver.getId())).thenReturn(Optional.of(driverProfile));
        when(companyMembershipRepository.findFirstByUserIdAndActiveTrue(driver.getId())).thenReturn(Optional.empty());
        when(virtualStopRepository.findById(originStop.getId())).thenReturn(Optional.of(originStop));
        when(virtualStopRepository.findById(destinationStop.getId())).thenReturn(Optional.of(destinationStop));
        when(routeOfferRepository.findFirstByDriver_IdAndContextAndOriginStop_IdAndDestinationStop_IdOrderByDepartureTimeDesc(
                driver.getId(),
                ContextType.INDIVIDUAL,
                originStop.getId(),
                destinationStop.getId()
        )).thenReturn(Optional.of(existingRoute));
        RouteGeometryResult routeGeometry = new RouteGeometryResult(
                "updated-encoded-route",
                List.of(new RouteGeometryPointDTO(38.4766, 27.1768), new RouteGeometryPointDTO(38.4682, 27.2164)),
                6_500,
                960,
                "GOOGLE_ROUTES"
        );
        when(routeGeometryService.computeRoute(originStop, destinationStop, List.of())).thenReturn(routeGeometry);
        when(objectMapper.writeValueAsString(routeGeometry.routePath())).thenReturn("[{\"latitude\":38.4766,\"longitude\":27.1768}]");
        when(routeOfferRepository.save(any(RouteOffer.class))).thenAnswer(invocation -> invocation.getArgument(0));

        RouteOfferResponseDTO response = transport.offers.create(driver, request);

        ArgumentCaptor<RouteOffer> routeOfferCaptor = ArgumentCaptor.forClass(RouteOffer.class);
        org.mockito.Mockito.verify(routeOfferRepository).save(routeOfferCaptor.capture());
        RouteOffer savedRouteOffer = routeOfferCaptor.getValue();

        assertEquals(88L, savedRouteOffer.getId());
        assertEquals("Guncel gidis rotasi", savedRouteOffer.getNotes());
        assertEquals(2, savedRouteOffer.getAvailableSeats());
        assertEquals("updated-encoded-route", savedRouteOffer.getRouteEncodedPolyline());
        assertEquals(88L, response.getId());
    }

    @Test
    void createRouteOffer_acceptsDriverMapCoordinatesAndCreatesTemporaryStops() throws Exception {
        User driver = buildUser(21L, "Demo Surucu");
        DriverProfile driverProfile = buildApprovedDriver(driver);
        AtomicLong stopId = new AtomicLong(100L);

        RouteOfferRequestDTO request = new RouteOfferRequestDTO();
        request.setContext("INDIVIDUAL");
        request.setOriginLatitude(38.6076);
        request.setOriginLongitude(27.0703);
        request.setOriginName("Kalkis");
        request.setDestinationLatitude(38.4714);
        request.setDestinationLongitude(27.2167);
        request.setDestinationName("Varis");
        request.setAvailableSeats(0);
        request.setCompanyOnly(false);

        when(driverProfileRepository.findByUserId(driver.getId())).thenReturn(Optional.of(driverProfile));
        when(companyMembershipRepository.findFirstByUserIdAndActiveTrue(driver.getId())).thenReturn(Optional.empty());
        when(virtualStopRepository.findFirstByCreatedBy_IdAndTemporaryStopTrueAndLatitudeBetweenAndLongitudeBetween(
                anyLong(),
                anyDouble(),
                anyDouble(),
                anyDouble(),
                anyDouble()
        )).thenReturn(Optional.empty());
        when(virtualStopRepository.save(any(VirtualStop.class))).thenAnswer(invocation -> {
            VirtualStop stop = invocation.getArgument(0);
            stop.setId(stopId.getAndIncrement());
            return stop;
        });
        when(routeOfferRepository.findFirstByDriver_IdAndContextAndOriginStop_IdAndDestinationStop_IdOrderByDepartureTimeDesc(
                anyLong(),
                any(ContextType.class),
                anyLong(),
                anyLong()
        )).thenReturn(Optional.empty());
        RouteGeometryResult routeGeometry = new RouteGeometryResult(
                "coordinate-route",
                List.of(new RouteGeometryPointDTO(38.6076, 27.0703), new RouteGeometryPointDTO(38.4714, 27.2167)),
                49_000,
                3_900,
                "GOOGLE_ROUTES"
        );
        when(routeGeometryService.computeRoute(any(VirtualStop.class), any(VirtualStop.class), any())).thenReturn(routeGeometry);
        when(objectMapper.writeValueAsString(routeGeometry.routePath())).thenReturn("[{\"latitude\":38.6076,\"longitude\":27.0703}]");
        when(routeOfferRepository.save(any(RouteOffer.class))).thenAnswer(invocation -> {
            RouteOffer routeOffer = invocation.getArgument(0);
            routeOffer.setId(701L);
            return routeOffer;
        });

        RouteOfferResponseDTO response = transport.offers.create(driver, request);

        ArgumentCaptor<RouteOffer> routeOfferCaptor = ArgumentCaptor.forClass(RouteOffer.class);
        org.mockito.Mockito.verify(routeOfferRepository).save(routeOfferCaptor.capture());
        RouteOffer savedRouteOffer = routeOfferCaptor.getValue();

        assertEquals(701L, response.getId());
        assertEquals("Kalkis", response.getOriginStopName());
        assertEquals("Varis", response.getDestinationStopName());
        assertEquals(4, savedRouteOffer.getAvailableSeats());
        assertEquals("coordinate-route", savedRouteOffer.getRouteEncodedPolyline());
        assertEquals("GOOGLE_ROUTES", savedRouteOffer.getRoutingProvider());
        assertTrue(savedRouteOffer.getOriginStop().isTemporaryStop());
        assertTrue(savedRouteOffer.getDestinationStop().isTemporaryStop());
        assertSame(driver, savedRouteOffer.getOriginStop().getCreatedBy());
        assertSame(driver, savedRouteOffer.getDestinationStop().getCreatedBy());
        assertEquals(StopType.PUBLIC, savedRouteOffer.getOriginStop().getStopType());
        assertEquals(StopType.PUBLIC, savedRouteOffer.getDestinationStop().getStopType());
    }

    @Test
    void listRouteCandidates_keepsGoogleOrderAndMarksRecommended() {
        User driver = buildUser(21L, "Demo Surucu");
        DriverProfile driverProfile = buildApprovedDriver(driver);
        RouteCandidateRequestDTO request = new RouteCandidateRequestDTO();
        request.setContext("INDIVIDUAL");
        request.setOriginLatitude(0.0);
        request.setOriginLongitude(0.0);
        request.setDestinationLatitude(0.0);
        request.setDestinationLongitude(0.02);

        RouteGeometryResult highwayRoute = new RouteGeometryResult(
                "highway-route",
                List.of(new RouteGeometryPointDTO(0.0, 0.0), new RouteGeometryPointDTO(0.0, 0.02)),
                2_226,
                300,
                "GOOGLE_ROUTES"
        );
        RouteGeometryResult stopFriendlyRoute = new RouteGeometryResult(
                "avoid-route",
                List.of(
                        new RouteGeometryPointDTO(0.0, 0.0),
                        new RouteGeometryPointDTO(0.01, 0.01),
                        new RouteGeometryPointDTO(0.0, 0.02)
                ),
                2_800,
                420,
                "GOOGLE_ROUTES_AVOID_HIGHWAYS"
        );

        when(driverProfileRepository.findByUserId(driver.getId())).thenReturn(Optional.of(driverProfile));
        when(companyMembershipRepository.findFirstByUserIdAndActiveTrue(driver.getId())).thenReturn(Optional.empty());
        when(routeGeometryService.computeRouteCandidates(any(VirtualStop.class), any(VirtualStop.class), any()))
                .thenReturn(List.of(highwayRoute, stopFriendlyRoute));
        when(virtualStopRepository.findAll()).thenReturn(List.of(
                buildStop(101L, "Durak 1", 0.0100, 0.0060, 150),
                buildStop(102L, "Durak 2", 0.0100, 0.0080, 150),
                buildStop(103L, "Durak 3", 0.0100, 0.0100, 150),
                buildStop(104L, "Durak 4", 0.0100, 0.0120, 150),
                buildStop(105L, "Durak 5", 0.0100, 0.0140, 150)
        ));

        List<RouteCandidateResponseDTO> candidates = transport.offers.candidates(driver, request);

        // Google'ın ilk rotası (önerilen) durak kapsamı az olsa bile başta ve işaretli kalır
        assertEquals(2, candidates.size());
        assertEquals("GOOGLE_ROUTES", candidates.getFirst().getSource());
        assertTrue(candidates.getFirst().isRecommended());
        assertEquals(0, candidates.getFirst().getCoveredStopCount());
        assertEquals("Durak kapsami yok; otoban agirlikli olabilir.", candidates.getFirst().getWarning());
        assertEquals("GOOGLE_ROUTES_AVOID_HIGHWAYS", candidates.get(1).getSource());
        assertFalse(candidates.get(1).isRecommended());
        assertEquals(5, candidates.get(1).getCoveredStopCount());
    }

    @Test
    void createRouteOffer_withSelectedCandidatePersistsSelectedGeometryAndCoverage() throws Exception {
        User driver = buildUser(21L, "Demo Surucu");
        DriverProfile driverProfile = buildApprovedDriver(driver);
        AtomicLong stopId = new AtomicLong(200L);
        RouteGeometryResult highwayRoute = new RouteGeometryResult(
                "highway-route",
                List.of(new RouteGeometryPointDTO(0.0, 0.0), new RouteGeometryPointDTO(0.0, 0.02)),
                2_226,
                300,
                "GOOGLE_ROUTES"
        );
        RouteGeometryResult stopFriendlyRoute = new RouteGeometryResult(
                "avoid-route",
                List.of(
                        new RouteGeometryPointDTO(0.0, 0.0),
                        new RouteGeometryPointDTO(0.01, 0.01),
                        new RouteGeometryPointDTO(0.0, 0.02)
                ),
                2_800,
                420,
                "GOOGLE_ROUTES_AVOID_HIGHWAYS"
        );

        RouteOfferRequestDTO request = new RouteOfferRequestDTO();
        request.setContext("INDIVIDUAL");
        request.setOriginLatitude(0.0);
        request.setOriginLongitude(0.0);
        request.setDestinationLatitude(0.0);
        request.setDestinationLongitude(0.02);
        request.setSelectedCandidateKey(candidateKey(stopFriendlyRoute));
        request.setAvailableSeats(2);

        when(driverProfileRepository.findByUserId(driver.getId())).thenReturn(Optional.of(driverProfile));
        when(companyMembershipRepository.findFirstByUserIdAndActiveTrue(driver.getId())).thenReturn(Optional.empty());
        when(virtualStopRepository.findFirstByCreatedBy_IdAndTemporaryStopTrueAndLatitudeBetweenAndLongitudeBetween(
                anyLong(),
                anyDouble(),
                anyDouble(),
                anyDouble(),
                anyDouble()
        )).thenReturn(Optional.empty());
        when(virtualStopRepository.save(any(VirtualStop.class))).thenAnswer(invocation -> {
            VirtualStop stop = invocation.getArgument(0);
            stop.setId(stopId.getAndIncrement());
            return stop;
        });
        when(virtualStopRepository.findAll()).thenReturn(List.of(
                buildStop(101L, "Durak 1", 0.0100, 0.0060, 150),
                buildStop(102L, "Durak 2", 0.0100, 0.0080, 150),
                buildStop(103L, "Durak 3", 0.0100, 0.0100, 150),
                buildStop(104L, "Durak 4", 0.0100, 0.0120, 150),
                buildStop(105L, "Durak 5", 0.0100, 0.0140, 150)
        ));
        when(routeGeometryService.computeRouteCandidates(any(VirtualStop.class), any(VirtualStop.class), any()))
                .thenReturn(List.of(highwayRoute, stopFriendlyRoute));
        when(routeOfferRepository.findFirstByDriver_IdAndContextAndOriginStop_IdAndDestinationStop_IdOrderByDepartureTimeDesc(
                anyLong(),
                any(ContextType.class),
                anyLong(),
                anyLong()
        )).thenReturn(Optional.empty());
        when(objectMapper.writeValueAsString(any())).thenReturn("[]");
        when(routeOfferRepository.save(any(RouteOffer.class))).thenAnswer(invocation -> {
            RouteOffer routeOffer = invocation.getArgument(0);
            routeOffer.setId(701L);
            return routeOffer;
        });

        RouteOfferResponseDTO response = transport.offers.create(driver, request);

        ArgumentCaptor<RouteOffer> routeOfferCaptor = ArgumentCaptor.forClass(RouteOffer.class);
        org.mockito.Mockito.verify(routeOfferRepository).save(routeOfferCaptor.capture());
        RouteOffer savedRouteOffer = routeOfferCaptor.getValue();

        assertEquals(701L, response.getId());
        assertEquals("avoid-route", savedRouteOffer.getRouteEncodedPolyline());
        assertEquals("GOOGLE_ROUTES_AVOID_HIGHWAYS", savedRouteOffer.getRouteCandidateSource());
        assertEquals(5, savedRouteOffer.getCoveredStopCount());
        assertEquals(2_800, savedRouteOffer.getRouteDistanceMeters());
        assertEquals(420, savedRouteOffer.getRouteDurationSeconds());
    }

    @Test
    void createRouteOffer_withExpiredCandidateKeyReturnsConflict() {
        User driver = buildUser(21L, "Demo Surucu");
        DriverProfile driverProfile = buildApprovedDriver(driver);
        AtomicLong stopId = new AtomicLong(200L);
        RouteGeometryResult route = new RouteGeometryResult(
                "fresh-route",
                List.of(new RouteGeometryPointDTO(0.0, 0.0), new RouteGeometryPointDTO(0.0, 0.02)),
                2_226,
                300,
                "GOOGLE_ROUTES"
        );

        RouteOfferRequestDTO request = new RouteOfferRequestDTO();
        request.setContext("INDIVIDUAL");
        request.setOriginLatitude(0.0);
        request.setOriginLongitude(0.0);
        request.setDestinationLatitude(0.0);
        request.setDestinationLongitude(0.02);
        request.setSelectedCandidateKey("expired");
        request.setAvailableSeats(2);

        when(driverProfileRepository.findByUserId(driver.getId())).thenReturn(Optional.of(driverProfile));
        when(companyMembershipRepository.findFirstByUserIdAndActiveTrue(driver.getId())).thenReturn(Optional.empty());
        when(virtualStopRepository.findFirstByCreatedBy_IdAndTemporaryStopTrueAndLatitudeBetweenAndLongitudeBetween(
                anyLong(),
                anyDouble(),
                anyDouble(),
                anyDouble(),
                anyDouble()
        )).thenReturn(Optional.empty());
        when(virtualStopRepository.save(any(VirtualStop.class))).thenAnswer(invocation -> {
            VirtualStop stop = invocation.getArgument(0);
            stop.setId(stopId.getAndIncrement());
            return stop;
        });
        when(routeOfferRepository.findFirstByDriver_IdAndContextAndOriginStop_IdAndDestinationStop_IdOrderByDepartureTimeDesc(
                anyLong(),
                any(ContextType.class),
                anyLong(),
                anyLong()
        )).thenReturn(Optional.empty());
        when(routeGeometryService.computeRouteCandidates(any(VirtualStop.class), any(VirtualStop.class), any()))
                .thenReturn(List.of(route));
        when(virtualStopRepository.findAll()).thenReturn(List.of());

        ConflictException exception = assertThrows(
                ConflictException.class,
                () -> transport.offers.create(driver, request)
        );

        assertEquals(409, exception.getStatus().value());
        assertEquals("CANDIDATE_EXPIRED", exception.getCode());
    }

    @Test
    void createRideRequest_usesPassengerSelectedStopsWithoutGeometryValidation() {
        User driver = buildUser(21L, "Demo Surucu");
        User passenger = buildUser(34L, "Demo Yolcu");
        approveDrivers(driver);

        VirtualStop routeOrigin = buildStop(1L, "Kadikoy Rihtim", 40.9927, 29.0277, 150);
        VirtualStop selectedOrigin = buildStop(2L, "Ayrilik Cesmesi", 41.0050, 29.0222, 200);
        VirtualStop selectedDestination = buildStop(3L, "Zincirlikuyu", 41.0300, 29.0110, 200);
        VirtualStop routeDestination = buildStop(4L, "Besiktas Iskele", 41.0422, 29.0055, 150);

        RouteOffer routeOffer = new RouteOffer();
        routeOffer.setId(90L);
        routeOffer.setDriver(driver);
        routeOffer.setContext(ContextType.INDIVIDUAL);
        routeOffer.setOriginStop(routeOrigin);
        routeOffer.setDestinationStop(routeDestination);
        routeOffer.setAvailableSeats(3);

        TripSession activeTrip = new TripSession();
        activeTrip.setRouteOffer(routeOffer);
        activeTrip.setDriver(driver);
        activeTrip.setStatus(TripSessionStatus.STARTED);
        activeTrip.setStartedAt(LocalDateTime.now());

        RideRequestCreateRequestDTO request = new RideRequestCreateRequestDTO();
        request.setRouteOfferId(routeOffer.getId());
        request.setOriginStopId(selectedOrigin.getId());
        request.setDestinationStopId(selectedDestination.getId());
        request.setRequestedSeats(1);

        Subscription activeSubscription = new Subscription();
        activeSubscription.setStatus("ACTIVE");
        activeSubscription.setStartDate(LocalDateTime.now().minusDays(1));
        activeSubscription.setEndDate(LocalDateTime.now().plusDays(2));

        when(routeOfferRepository.findByIdForUpdate(routeOffer.getId())).thenReturn(Optional.of(routeOffer));
        when(tripSessionRepository.findFirstByRouteOffer_IdAndStatusOrderByStartedAtDesc(routeOffer.getId(), TripSessionStatus.STARTED))
                .thenReturn(Optional.of(activeTrip));
        when(rideRequestRepository.findAllByRouteOfferId(routeOffer.getId())).thenReturn(List.of());
        when(subscriptionRepository.findFirstByUserIdAndStatusOrderByEndDateDesc(passenger.getId(), "ACTIVE"))
                .thenReturn(Optional.of(activeSubscription));
        when(virtualStopRepository.findById(selectedOrigin.getId())).thenReturn(Optional.of(selectedOrigin));
        when(virtualStopRepository.findById(selectedDestination.getId())).thenReturn(Optional.of(selectedDestination));
        when(rideRequestRepository.save(any(RideRequest.class))).thenAnswer(invocation -> {
            RideRequest rideRequest = invocation.getArgument(0);
            rideRequest.setId(501L);
            return rideRequest;
        });

        RideRequestResponseDTO response = transport.requests.create(passenger, request);

        ArgumentCaptor<RideRequest> rideRequestCaptor = ArgumentCaptor.forClass(RideRequest.class);
        org.mockito.Mockito.verify(rideRequestRepository).save(rideRequestCaptor.capture());
        RideRequest savedRideRequest = rideRequestCaptor.getValue();

        assertSame(selectedOrigin, savedRideRequest.getOriginStop());
        assertSame(selectedDestination, savedRideRequest.getDestinationStop());
        assertEquals(501L, response.getId());
        assertEquals("PENDING", response.getStatus());
        assertEquals("Ayrilik Cesmesi", response.getOriginStopName());
        assertEquals("Zincirlikuyu", response.getDestinationStopName());
        assertEquals(1, response.getRequestedSeats());
    }

    @Test
    void listRouteMatches_returnsDistanceMetricsForActiveRoutes() throws Exception {
        User driver = buildUser(21L, "Aktif Surucu");
        User passenger = buildUser(34L, "Demo Yolcu");
        approveDrivers(driver);
        VirtualStop routeOrigin = buildStop(1L, "Baslangic", 0.0, 0.0, 150);
        VirtualStop routeDestination = buildStop(2L, "Varis", 0.0, 0.02, 150);

        RouteOffer routeOffer = new RouteOffer();
        routeOffer.setId(90L);
        routeOffer.setDriver(driver);
        routeOffer.setContext(ContextType.INDIVIDUAL);
        routeOffer.setOriginStop(routeOrigin);
        routeOffer.setDestinationStop(routeDestination);
        routeOffer.setAvailableSeats(2);

        TripSession activeTrip = new TripSession();
        activeTrip.setId(701L);
        activeTrip.setRouteOffer(routeOffer);
        activeTrip.setDriver(driver);
        activeTrip.setStatus(TripSessionStatus.STARTED);
        activeTrip.setStartedAt(LocalDateTime.of(2026, 4, 29, 9, 0));

        RouteMatchRequestDTO request = new RouteMatchRequestDTO();
        request.setContext("INDIVIDUAL");
        request.setPickupLatitude(0.001);
        request.setPickupLongitude(0.005);
        request.setDestinationLatitude(0.001);
        request.setDestinationLongitude(0.015);
        request.setRequestedSeats(1);

        List<RouteGeometryPointDTO> routePath = List.of(
                new RouteGeometryPointDTO(0.0, 0.0),
                new RouteGeometryPointDTO(0.0, 0.02)
        );
        RouteGeometryResult routeGeometry = new RouteGeometryResult("encoded-route", routePath, 2_226, 300, "GOOGLE_ROUTES");

        when(companyMembershipRepository.findFirstByUserIdAndActiveTrue(passenger.getId())).thenReturn(Optional.empty());
        when(tripSessionRepository.findAllByStatusOrderByStartedAtDesc(TripSessionStatus.STARTED)).thenReturn(List.of(activeTrip));
        when(routeGeometryService.computeRoute(routeOrigin, routeDestination, List.of())).thenReturn(routeGeometry);
        when(objectMapper.writeValueAsString(routePath)).thenReturn("[{\"latitude\":0.0,\"longitude\":0.0}]");
        when(routeOfferRepository.save(any(RouteOffer.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(rideRequestRepository.findAllByRouteOfferId(routeOffer.getId())).thenReturn(List.of());
        when(roadSnapService.snapToNearestRoad(0.001, 0.005))
                .thenReturn(new RoadSnapResult(0.001, 0.005, "RAW_COORDINATE", false));
        when(roadSnapService.snapToNearestRoad(0.001, 0.015))
                .thenReturn(new RoadSnapResult(0.001, 0.015, "RAW_COORDINATE", false));

        List<RouteMatchResponseDTO> response = transport.matches.find(passenger, request);

        assertEquals(1, response.size());
        RouteMatchResponseDTO match = response.getFirst();
        assertEquals(routeOffer.getId(), match.getRouteOfferId());
        assertEquals(activeTrip.getId(), match.getActiveTripId());
        assertTrue(match.isRequestable());
        assertEquals("EXCELLENT", match.getMatchQuality());
        assertEquals(111, match.getPickupWalkMeters());
        assertEquals(111, match.getDestinationWalkMeters());
        assertEquals(557, match.getPickupRouteOffsetMeters());
        assertEquals(1670, match.getDropoffRouteOffsetMeters());
    }

    @Test
    void createRideRequest_withCoordinatesPersistsRouteMatchedStopsAndDistances() throws Exception {
        User driver = buildUser(21L, "Aktif Surucu");
        User passenger = buildUser(34L, "Demo Yolcu");
        approveDrivers(driver);
        VirtualStop routeOrigin = buildStop(1L, "Baslangic", 0.0, 0.0, 150);
        VirtualStop routeDestination = buildStop(2L, "Varis", 0.0, 0.02, 150);

        RouteOffer routeOffer = new RouteOffer();
        routeOffer.setId(90L);
        routeOffer.setDriver(driver);
        routeOffer.setContext(ContextType.INDIVIDUAL);
        routeOffer.setOriginStop(routeOrigin);
        routeOffer.setDestinationStop(routeDestination);
        routeOffer.setAvailableSeats(2);

        TripSession activeTrip = new TripSession();
        activeTrip.setId(701L);
        activeTrip.setRouteOffer(routeOffer);
        activeTrip.setDriver(driver);
        activeTrip.setStatus(TripSessionStatus.STARTED);
        activeTrip.setStartedAt(LocalDateTime.of(2026, 4, 29, 9, 0));

        RideRequestCreateRequestDTO request = new RideRequestCreateRequestDTO();
        request.setRouteOfferId(routeOffer.getId());
        request.setPickupLatitude(0.001);
        request.setPickupLongitude(0.005);
        request.setDestinationLatitude(0.001);
        request.setDestinationLongitude(0.015);
        request.setRequestedSeats(1);

        Subscription activeSubscription = new Subscription();
        activeSubscription.setStatus("ACTIVE");
        activeSubscription.setStartDate(LocalDateTime.now().minusDays(1));
        activeSubscription.setEndDate(LocalDateTime.now().plusDays(2));

        List<RouteGeometryPointDTO> routePath = List.of(
                new RouteGeometryPointDTO(0.0, 0.0),
                new RouteGeometryPointDTO(0.0, 0.02)
        );
        RouteGeometryResult routeGeometry = new RouteGeometryResult("encoded-route", routePath, 2_226, 300, "GOOGLE_ROUTES");
        AtomicLong stopId = new AtomicLong(100L);

        when(routeOfferRepository.findByIdForUpdate(routeOffer.getId())).thenReturn(Optional.of(routeOffer));
        when(tripSessionRepository.findFirstByRouteOffer_IdAndStatusOrderByStartedAtDesc(routeOffer.getId(), TripSessionStatus.STARTED))
                .thenReturn(Optional.of(activeTrip));
        when(subscriptionRepository.findFirstByUserIdAndStatusOrderByEndDateDesc(passenger.getId(), "ACTIVE"))
                .thenReturn(Optional.of(activeSubscription));
        when(rideRequestRepository.findAllByRouteOfferId(routeOffer.getId())).thenReturn(List.of());
        when(routeGeometryService.computeRoute(routeOrigin, routeDestination, List.of())).thenReturn(routeGeometry);
        when(objectMapper.writeValueAsString(routePath)).thenReturn("[{\"latitude\":0.0,\"longitude\":0.0}]");
        when(routeOfferRepository.save(any(RouteOffer.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(roadSnapService.snapToNearestRoad(0.001, 0.005))
                .thenReturn(new RoadSnapResult(0.001, 0.005, "RAW_COORDINATE", false));
        when(roadSnapService.snapToNearestRoad(0.001, 0.015))
                .thenReturn(new RoadSnapResult(0.001, 0.015, "RAW_COORDINATE", false));
        when(virtualStopRepository.save(any(VirtualStop.class))).thenAnswer(invocation -> {
            VirtualStop stop = invocation.getArgument(0);
            stop.setId(stopId.getAndIncrement());
            return stop;
        });
        when(rideRequestRepository.save(any(RideRequest.class))).thenAnswer(invocation -> {
            RideRequest rideRequest = invocation.getArgument(0);
            rideRequest.setId(501L);
            return rideRequest;
        });

        RideRequestResponseDTO response = transport.requests.create(passenger, request);

        ArgumentCaptor<RideRequest> rideRequestCaptor = ArgumentCaptor.forClass(RideRequest.class);
        org.mockito.Mockito.verify(rideRequestRepository).save(rideRequestCaptor.capture());
        RideRequest savedRideRequest = rideRequestCaptor.getValue();

        assertEquals(501L, response.getId());
        assertEquals("PENDING", response.getStatus());
        assertEquals("Sanal durak", savedRideRequest.getOriginStop().getName());
        assertEquals(0.0, savedRideRequest.getOriginStop().getLatitude(), 0.000001);
        assertEquals(0.005, savedRideRequest.getOriginStop().getLongitude(), 0.000001);
        assertEquals(0.0, savedRideRequest.getDestinationStop().getLatitude(), 0.000001);
        assertEquals(0.015, savedRideRequest.getDestinationStop().getLongitude(), 0.000001);
        assertEquals(0.001, savedRideRequest.getRequestedPickupLatitude(), 0.000001);
        assertEquals(111, savedRideRequest.getPickupWalkMeters());
        assertEquals(111, savedRideRequest.getDestinationWalkMeters());
        assertEquals("EXCELLENT", response.getMatchQuality());
        assertEquals("RAW_COORDINATE+RAW_COORDINATE+ROUTE_POLYLINE", response.getMatchProvider());
    }

    private User buildUser(Long id, String fullName) {
        User user = new User();
        user.setId(id);
        user.setFullName(fullName);
        return user;
    }

    private String candidateKey(RouteGeometryResult geometry) {
        String rawKey = geometry.provider() + "|" + geometry.encodedPolyline();
        return UUID.nameUUIDFromBytes(rawKey.getBytes(StandardCharsets.UTF_8)).toString();
    }

    private DriverProfile buildApprovedDriver(User driver) {
        DriverProfile driverProfile = new DriverProfile();
        driverProfile.setUser(driver);
        driverProfile.setStatus(DriverApplicationStatus.APPROVED);
        return driverProfile;
    }

    private VirtualStop buildStop(Long id,
                                  String name,
                                  double latitude,
                                  double longitude,
                                  int radiusMeters) {
        VirtualStop stop = new VirtualStop();
        stop.setId(id);
        stop.setName(name);
        stop.setStopType(StopType.PUBLIC);
        stop.setLatitude(latitude);
        stop.setLongitude(longitude);
        stop.setRadiusMeters(radiusMeters);
        stop.setActive(true);
        return stop;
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
