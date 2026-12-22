package com.startup.social.service;

import com.startup.social.entity.ContextType;
import com.startup.social.entity.DriverApplicationStatus;
import com.startup.social.entity.DriverPointTransaction;
import com.startup.social.entity.DriverPointTransactionType;
import com.startup.social.entity.DriverProfile;
import com.startup.social.entity.RideRequest;
import com.startup.social.entity.RideRequestStatus;
import com.startup.social.entity.RouteOffer;
import com.startup.social.entity.User;
import com.startup.social.repository.DriverPointTransactionRepository;
import com.startup.social.repository.DriverProfileRepository;
import com.startup.social.repository.VenueRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DriverPointServiceTest {

    @Mock
    private DriverProfileRepository driverProfileRepository;

    @Mock
    private DriverPointTransactionRepository driverPointTransactionRepository;

    @Mock
    private VenueRepository venueRepository;

    @Mock
    private jakarta.persistence.EntityManager entityManager;

    @InjectMocks
    private DriverPointService driverPointService;

    @Test
    void awardPointsForCompletedRide_updatesEligibleDriverBalanceAndCreatesLedgerEntry() {
        User driver = new User();
        driver.setId(17L);
        driver.setFullName("Bireysel Surucu");

        DriverProfile driverProfile = new DriverProfile();
        driverProfile.setUser(driver);
        driverProfile.setStatus(DriverApplicationStatus.APPROVED);
        driverProfile.setCompanyOnly(false);
        driverProfile.setManagedByCompany(false);
        driverProfile.setRewardProgramEnabled(true);
        driverProfile.setRewardPointsPerPassenger(12);
        driverProfile.setRewardPointBalance(30);

        RouteOffer routeOffer = new RouteOffer();
        routeOffer.setDriver(driver);
        routeOffer.setContext(ContextType.INDIVIDUAL);
        routeOffer.setDepartureTime(LocalDateTime.now().plusHours(2));
        routeOffer.setAvailableSeats(3);

        RideRequest rideRequest = new RideRequest();
        rideRequest.setId(88L);
        rideRequest.setRouteOffer(routeOffer);
        rideRequest.setRequestedSeats(2);
        rideRequest.setStatus(RideRequestStatus.COMPLETED);
        rideRequest.setPassengerBoardedAt(LocalDateTime.now().minusMinutes(20));

        when(driverProfileRepository.findByUserId(driver.getId())).thenReturn(Optional.of(driverProfile));
        when(driverPointTransactionRepository.existsByRideRequestIdAndType(
                rideRequest.getId(),
                DriverPointTransactionType.RIDE_REWARD
        )).thenReturn(false);

        int awardedPoints = driverPointService.awardPointsForCompletedRide(rideRequest);

        assertEquals(24, awardedPoints);
        assertEquals(54, driverProfile.getRewardPointBalance());
        assertEquals(24, driverProfile.getTotalRewardPointsEarned());

        ArgumentCaptor<DriverPointTransaction> transactionCaptor = ArgumentCaptor.forClass(DriverPointTransaction.class);
        verify(driverProfileRepository).save(driverProfile);
        verify(driverPointTransactionRepository).save(transactionCaptor.capture());

        DriverPointTransaction savedTransaction = transactionCaptor.getValue();
        assertEquals(DriverPointTransactionType.RIDE_REWARD, savedTransaction.getType());
        assertEquals(24, savedTransaction.getPointsDelta());
        assertEquals(rideRequest, savedTransaction.getRideRequest());
    }

    @org.junit.jupiter.api.Test
    void awardPointsForCompletedRide_withoutPassengerBoardingAwardsNothing() {
        User driver = new User();
        driver.setId(17L);
        RouteOffer routeOffer = new RouteOffer();
        routeOffer.setDriver(driver);

        RideRequest rideRequest = new RideRequest();
        rideRequest.setId(89L);
        rideRequest.setRouteOffer(routeOffer);
        rideRequest.setRequestedSeats(2);
        rideRequest.setStatus(RideRequestStatus.COMPLETED);

        assertEquals(0, driverPointService.awardPointsForCompletedRide(rideRequest));
        org.mockito.Mockito.verifyNoInteractions(driverPointTransactionRepository);
    }
}
