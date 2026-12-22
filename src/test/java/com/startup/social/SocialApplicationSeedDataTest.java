package com.startup.social;

import com.startup.social.entity.Company;
import com.startup.social.entity.ContextType;
import com.startup.social.entity.DriverApplicationStatus;
import com.startup.social.entity.DriverProfile;
import com.startup.social.entity.Event;
import com.startup.social.entity.RideRequest;
import com.startup.social.entity.RideRequestStatus;
import com.startup.social.entity.Subscription;
import com.startup.social.entity.SubscriptionPlan;
import com.startup.social.entity.TripSession;
import com.startup.social.entity.TripSessionStatus;
import com.startup.social.entity.User;
import com.startup.social.entity.VehicleProfile;
import com.startup.social.entity.Venue;
import com.startup.social.entity.VirtualStop;
import com.startup.social.repository.CompanyMembershipRepository;
import com.startup.social.repository.CompanyRepository;
import com.startup.social.repository.DriverPointTransactionRepository;
import com.startup.social.repository.DriverProfileRepository;
import com.startup.social.repository.EventRepository;
import com.startup.social.repository.RideRequestRepository;
import com.startup.social.repository.RouteOfferRepository;
import com.startup.social.repository.StopSuggestionRepository;
import com.startup.social.repository.SubscriptionPlanRepository;
import com.startup.social.repository.SubscriptionRepository;
import com.startup.social.repository.TripSessionRepository;
import com.startup.social.repository.UserRepository;
import com.startup.social.repository.VehicleProfileRepository;
import com.startup.social.repository.VenueRepository;
import com.startup.social.repository.VirtualStopRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SocialApplicationSeedDataTest {

    @Mock
    private CompanyRepository companyRepository;

    @Mock
    private CompanyMembershipRepository companyMembershipRepository;

    @Mock
    private VenueRepository venueRepository;

    @Mock
    private EventRepository eventRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private DriverProfileRepository driverProfileRepository;

    @Mock
    private VehicleProfileRepository vehicleProfileRepository;

    @Mock
    private VirtualStopRepository virtualStopRepository;

    @Mock
    private RouteOfferRepository routeOfferRepository;

    @Mock
    private RideRequestRepository rideRequestRepository;

    @Mock
    private TripSessionRepository tripSessionRepository;

    @Mock
    private StopSuggestionRepository stopSuggestionRepository;

    @Mock
    private DriverPointTransactionRepository driverPointTransactionRepository;

    @Mock
    private SubscriptionPlanRepository subscriptionPlanRepository;

    @Mock
    private SubscriptionRepository subscriptionRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Test
    void seedData_seedsTransportScenarioUsersStopsRouteAndSubscriptions() throws Exception {
        SocialApplication application = new SocialApplication();

        Company company = new Company();
        company.setId(11L);
        company.setCode("ORNEKSIRKET");
        company.setName("Ornek Sirket");

        Venue venue = new Venue();
        venue.setId(20L);
        venue.setName("After Office House");

        Event companyEvent = new Event();
        companyEvent.setId(30L);
        companyEvent.setTitle("Ornek Sirket Townhall");
        companyEvent.setContext(ContextType.COMPANY);
        companyEvent.setCompany(company);

        SubscriptionPlan weeklyPlan = new SubscriptionPlan();
        weeklyPlan.setId(40L);
        weeklyPlan.setName("Haftalik Ulasim");

        SubscriptionPlan monthlyPlan = new SubscriptionPlan();
        monthlyPlan.setId(41L);
        monthlyPlan.setName("Aylik Ulasim");

        User demoUser = new User();
        demoUser.setId(50L);
        demoUser.setEmail("demo@ornek-sirket.example");

        User driverUser = new User();
        driverUser.setId(51L);
        driverUser.setEmail("driver@ornek-sirket.example");

        User route800Driver = new User();
        route800Driver.setId(52L);
        route800Driver.setEmail("driver800@ornek-sirket.example");

        User koprualtiPassenger = new User();
        koprualtiPassenger.setId(53L);
        koprualtiPassenger.setEmail("yolcu.koprualti@ornek-sirket.example");

        User anadoluPassenger = new User();
        anadoluPassenger.setId(54L);
        anadoluPassenger.setEmail("yolcu.anadolu@ornek-sirket.example");

        User bornovaPassenger = new User();
        bornovaPassenger.setId(55L);
        bornovaPassenger.setEmail("yolcu.bornova@ornek-sirket.example");

        User bayrakliPassenger = new User();
        bayrakliPassenger.setId(56L);
        bayrakliPassenger.setEmail("yolcu.bayrakli@ornek-sirket.example");

        Subscription activeSubscription = new Subscription();
        activeSubscription.setId(60L);
        Map<String, VirtualStop> savedStops = new HashMap<>();

        when(companyRepository.findByCode("ORNEKSIRKET")).thenReturn(Optional.of(company));
        when(venueRepository.count()).thenReturn(1L);
        when(venueRepository.findAll()).thenReturn(List.of(venue));
        when(subscriptionPlanRepository.findByName("Haftalik Ulasim")).thenReturn(Optional.of(weeklyPlan));
        when(subscriptionPlanRepository.findByName("Aylik Ulasim")).thenReturn(Optional.of(monthlyPlan));
        when(userRepository.findByEmail("demo@ornek-sirket.example")).thenReturn(Optional.of(demoUser));
        when(userRepository.findByEmail("driver@ornek-sirket.example")).thenReturn(Optional.of(driverUser));
        when(userRepository.findByEmail("driver800@ornek-sirket.example")).thenReturn(Optional.of(route800Driver));
        when(userRepository.findByEmail("yolcu.koprualti@ornek-sirket.example")).thenReturn(Optional.of(koprualtiPassenger));
        when(userRepository.findByEmail("yolcu.anadolu@ornek-sirket.example")).thenReturn(Optional.of(anadoluPassenger));
        when(userRepository.findByEmail("yolcu.bornova@ornek-sirket.example")).thenReturn(Optional.of(bornovaPassenger));
        when(userRepository.findByEmail("yolcu.bayrakli@ornek-sirket.example")).thenReturn(Optional.of(bayrakliPassenger));
        when(userRepository.findByEmail("yolcu.cigli@ornek-sirket.example")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("yolcu.ayyildiz@ornek-sirket.example")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("yolcu.alaybey@ornek-sirket.example")).thenReturn(Optional.empty());
        when(companyMembershipRepository.findFirstByUserIdAndActiveTrue(anyLong())).thenReturn(Optional.of(new com.startup.social.entity.CompanyMembership()));
        when(driverProfileRepository.findByUserId(driverUser.getId())).thenReturn(Optional.empty());
        when(driverProfileRepository.findByUserId(route800Driver.getId())).thenReturn(Optional.empty());
        when(driverProfileRepository.save(any(DriverProfile.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(vehicleProfileRepository.save(any(VehicleProfile.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(eventRepository.count()).thenReturn(1L);
        when(eventRepository.findAll()).thenReturn(List.of(companyEvent));
        when(virtualStopRepository.findFirstByName(anyString())).thenAnswer(invocation ->
                Optional.ofNullable(savedStops.get(invocation.getArgument(0))));
        when(virtualStopRepository.save(any(VirtualStop.class))).thenAnswer(invocation -> {
            VirtualStop stop = invocation.getArgument(0);
            savedStops.put(stop.getName(), stop);
            return stop;
        });
        when(virtualStopRepository.findUnreferencedTemporaryStops()).thenReturn(List.of());
        when(routeOfferRepository.findAllByOrderByDepartureTimeAsc()).thenReturn(List.of());
        when(routeOfferRepository.findFirstByDriver_IdAndContextAndOriginStop_IdAndDestinationStop_IdOrderByDepartureTimeDesc(
                route800Driver.getId(), ContextType.INDIVIDUAL, null, null
        )).thenReturn(Optional.empty());
        when(routeOfferRepository.save(any(com.startup.social.entity.RouteOffer.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(tripSessionRepository.save(any(TripSession.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(rideRequestRepository.save(any(RideRequest.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(rideRequestRepository.findAllByRouteOffer_Driver_IdOrderByCreatedAtDesc(route800Driver.getId())).thenReturn(List.of());
        when(rideRequestRepository.findAllByPassengerIdOrderByCreatedAtDesc(anyLong())).thenReturn(List.of());
        when(subscriptionRepository.findFirstByUserIdAndStatusOrderByEndDateDesc(demoUser.getId(), "ACTIVE"))
                .thenReturn(Optional.of(activeSubscription));
        when(subscriptionRepository.findFirstByUserIdAndStatusOrderByEndDateDesc(driverUser.getId(), "ACTIVE"))
                .thenReturn(Optional.empty());
        when(subscriptionRepository.findFirstByUserIdAndStatusOrderByEndDateDesc(route800Driver.getId(), "ACTIVE"))
                .thenReturn(Optional.empty());
        when(subscriptionRepository.findFirstByUserIdAndStatusOrderByEndDateDesc(koprualtiPassenger.getId(), "ACTIVE"))
                .thenReturn(Optional.empty());
        when(subscriptionRepository.findFirstByUserIdAndStatusOrderByEndDateDesc(anadoluPassenger.getId(), "ACTIVE"))
                .thenReturn(Optional.empty());
        when(subscriptionRepository.findFirstByUserIdAndStatusOrderByEndDateDesc(bornovaPassenger.getId(), "ACTIVE"))
                .thenReturn(Optional.empty());
        when(subscriptionRepository.findFirstByUserIdAndStatusOrderByEndDateDesc(bayrakliPassenger.getId(), "ACTIVE"))
                .thenReturn(Optional.empty());
        when(subscriptionRepository.save(any(Subscription.class))).thenAnswer(invocation -> invocation.getArgument(0));

        CommandLineRunner runner = application.seedData(
                companyRepository,
                companyMembershipRepository,
                venueRepository,
                eventRepository,
                userRepository,
                driverProfileRepository,
                vehicleProfileRepository,
                virtualStopRepository,
                routeOfferRepository,
                rideRequestRepository,
                tripSessionRepository,
                stopSuggestionRepository,
                driverPointTransactionRepository,
                subscriptionPlanRepository,
                subscriptionRepository,
                passwordEncoder,
                true,
                true, // demo verisi açık (yerel/test); yayında kapalıdır
                org.mockito.Mockito.mock(PlatformTransactionManager.class)
        );

        runner.run();

        ArgumentCaptor<DriverProfile> driverProfileCaptor = ArgumentCaptor.forClass(DriverProfile.class);
        verify(driverProfileRepository, atLeastOnce()).save(driverProfileCaptor.capture());
        List<String> seededLicenses = driverProfileCaptor.getAllValues().stream()
                .map(DriverProfile::getLicenseNumber)
                .collect(Collectors.toList());
        assertTrue(seededLicenses.contains("34DRIVER2026"));
        assertTrue(seededLicenses.contains("35ESHOT800"));
        assertTrue(driverProfileCaptor.getAllValues().stream()
                .allMatch(profile -> profile.getStatus() == DriverApplicationStatus.APPROVED));
        assertTrue(driverProfileCaptor.getAllValues().stream()
                .anyMatch(profile -> "35ESHOT800".equals(profile.getLicenseNumber())
                        && profile.isRewardProgramEnabled()
                        && profile.getRewardPointsPerPassenger() == 12
                        && profile.getRewardPointBalance() == 120));

        ArgumentCaptor<VehicleProfile> vehicleProfileCaptor = ArgumentCaptor.forClass(VehicleProfile.class);
        verify(vehicleProfileRepository, atLeastOnce()).save(vehicleProfileCaptor.capture());
        List<String> seededPlates = vehicleProfileCaptor.getAllValues().stream()
                .map(VehicleProfile::getPlateNumber)
                .collect(Collectors.toList());
        assertTrue(seededPlates.contains("35ORN001"));
        assertTrue(seededPlates.contains("35ORN800"));

        ArgumentCaptor<VirtualStop> stopCaptor = ArgumentCaptor.forClass(VirtualStop.class);
        verify(virtualStopRepository, atLeastOnce()).save(stopCaptor.capture());
        List<String> seededStopNames = stopCaptor.getAllValues().stream()
                .map(VirtualStop::getName)
                .collect(Collectors.toList());
        assertTrue(seededStopNames.contains("Kadikoy Rihtim"));
        assertTrue(seededStopNames.contains("Ornek Sirket Genel Merkez"));
        assertTrue(seededStopNames.contains("Ayyildiz"));
        assertTrue(seededStopNames.contains("Anadolu Caddesi Giris"));
        assertTrue(seededStopNames.contains("Turkcell Merkez"));
        assertTrue(seededStopNames.contains("Bayrakli Ust Gecit"));

        verify(routeOfferRepository).findAllByOrderByDepartureTimeAsc();
        ArgumentCaptor<com.startup.social.entity.RouteOffer> routeOfferCaptor =
                ArgumentCaptor.forClass(com.startup.social.entity.RouteOffer.class);
        verify(routeOfferRepository).save(routeOfferCaptor.capture());
        assertEquals(route800Driver, routeOfferCaptor.getValue().getDriver());
        assertEquals("800 test rotasi Menemen - Cigli - Anadolu - Bornova - Turkcell", routeOfferCaptor.getValue().getNotes());
        assertEquals("seed-eshot-800", routeOfferCaptor.getValue().getRoutingProvider());
        assertTrue(routeOfferCaptor.getValue().getRoutePathJson().contains("\"latitude\":38.493200"));
        assertTrue(routeOfferCaptor.getValue().getRoutePathJson().contains("\"latitude\":38.464172"));
        assertTrue(routeOfferCaptor.getValue().getRoutePathJson().contains("\"longitude\":27.216700"));

        ArgumentCaptor<TripSession> tripSessionCaptor = ArgumentCaptor.forClass(TripSession.class);
        verify(tripSessionRepository).save(tripSessionCaptor.capture());
        assertEquals(route800Driver, tripSessionCaptor.getValue().getDriver());
        assertEquals(routeOfferCaptor.getValue(), tripSessionCaptor.getValue().getRouteOffer());
        assertEquals(TripSessionStatus.STARTED, tripSessionCaptor.getValue().getStatus());

        ArgumentCaptor<RideRequest> rideRequestCaptor = ArgumentCaptor.forClass(RideRequest.class);
        verify(rideRequestRepository).save(rideRequestCaptor.capture());
        assertEquals(routeOfferCaptor.getValue(), rideRequestCaptor.getValue().getRouteOffer());
        assertEquals(bayrakliPassenger, rideRequestCaptor.getValue().getPassenger());
        assertEquals("Bayrakli Ust Gecit", rideRequestCaptor.getValue().getOriginStop().getName());
        assertEquals("Turkcell Merkez", rideRequestCaptor.getValue().getDestinationStop().getName());
        assertEquals(RideRequestStatus.APPROVED, rideRequestCaptor.getValue().getStatus());
        assertEquals(0, rideRequestCaptor.getValue().getPickupWalkMeters());
        assertEquals(36_500, rideRequestCaptor.getValue().getPickupRouteOffsetMeters());

        ArgumentCaptor<Subscription> subscriptionCaptor = ArgumentCaptor.forClass(Subscription.class);
        verify(subscriptionRepository, atLeastOnce()).save(subscriptionCaptor.capture());
        List<User> subscribedUsers = subscriptionCaptor.getAllValues().stream()
                .map(Subscription::getUser)
                .collect(Collectors.toList());
        assertTrue(subscribedUsers.contains(driverUser));
        assertTrue(subscribedUsers.contains(route800Driver));
        assertTrue(subscribedUsers.contains(koprualtiPassenger));
        assertTrue(subscribedUsers.contains(anadoluPassenger));
        assertTrue(subscribedUsers.contains(bornovaPassenger));
        assertTrue(subscribedUsers.contains(bayrakliPassenger));
        assertTrue(subscriptionCaptor.getAllValues().stream()
                .allMatch(subscription -> subscription.getPlan() == weeklyPlan && "ACTIVE".equals(subscription.getStatus())));
    }
}
