package com.startup.social.driver;

import com.startup.social.dto.DriverProfileResponseDTO;
import com.startup.social.exception.BadRequestException;
import com.startup.social.exception.ForbiddenException;
import com.startup.social.exception.ConflictException;

import com.startup.social.dto.DriverPointRedemptionRequestDTO;
import com.startup.social.entity.DriverPointTransaction;
import com.startup.social.entity.DriverPointTransactionType;
import com.startup.social.entity.DriverProfile;
import com.startup.social.entity.DriverApplicationStatus;
import com.startup.social.entity.RideRequest;
import com.startup.social.entity.RideRequestStatus;
import com.startup.social.entity.Venue;
import com.startup.social.entity.User;
import com.startup.social.repository.DriverPointTransactionRepository;
import com.startup.social.repository.DriverProfileRepository;
import com.startup.social.event.Venues;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class DriverPointService implements DriverPoints {


    private final DriverProfileRepository driverProfileRepository;
    private final DriverPointTransactionRepository driverPointTransactionRepository;
    private final Venues venues;
    private final EntityManager entityManager;

    DriverPointService(DriverProfileRepository driverProfileRepository,
                              DriverPointTransactionRepository driverPointTransactionRepository,
                              Venues venues,
                              EntityManager entityManager) {
        this.driverProfileRepository = driverProfileRepository;
        this.driverPointTransactionRepository = driverPointTransactionRepository;
        this.venues = venues;
        this.entityManager = entityManager;
    }

    @Transactional
    @Override
    public int award(RideRequest rideRequest) {
        if (rideRequest.getStatus() != RideRequestStatus.COMPLETED) {
            throw new ConflictException("Driver points can only be awarded after ride completion");
        }

        // Kotuye kullanim korumasi: yolcu binisi onaylamadiysa puan yok.
        if (rideRequest.getPassengerBoardedAt() == null) {
            return 0;
        }

        DriverProfile driverProfile = driverProfileRepository.findByUserId(rideRequest.getRouteOffer().getDriver().getId())
                .orElseThrow(() -> new IllegalStateException("Driver profile not found for completed ride"));

        if (!driverProfile.isRewardProgramEnabled() || driverProfile.getRewardPointsPerPassenger() <= 0) {
            return 0;
        }

        lockBalance(driverProfile);
        if (driverPointTransactionRepository.existsByRideRequestIdAndType(
                rideRequest.getId(),
                DriverPointTransactionType.RIDE_REWARD
        )) {
            return 0;
        }

        int awardedPoints = rideRequest.getRequestedSeats() * driverProfile.getRewardPointsPerPassenger();
        if (awardedPoints <= 0) {
            return 0;
        }

        driverProfile.setRewardPointBalance(driverProfile.getRewardPointBalance() + awardedPoints);
        driverProfile.setTotalRewardPointsEarned(driverProfile.getTotalRewardPointsEarned() + awardedPoints);
        driverProfileRepository.save(driverProfile);

        DriverPointTransaction transaction = new DriverPointTransaction();
        transaction.setDriverProfile(driverProfile);
        transaction.setRideRequest(rideRequest);
        transaction.setType(DriverPointTransactionType.RIDE_REWARD);
        transaction.setPointsDelta(awardedPoints);
        transaction.setNote("Completed ride reward");
        driverPointTransactionRepository.save(transaction);
        return awardedPoints;
    }

    @Transactional
    @Override
    public DriverProfileResponseDTO redeem(User user, DriverPointRedemptionRequestDTO request) {
        DriverProfile driverProfile = driverProfileRepository.findByUserId(user.getId())
                .orElseThrow(() -> new ForbiddenException("DRIVER_PROFILE_REQUIRED", "Driver profile not found"));

        if (driverProfile.getStatus() != DriverApplicationStatus.APPROVED) {
            throw new ForbiddenException("DRIVER_NOT_APPROVED", "Driver must be approved before redeeming points");
        }

        if (request.getPoints() <= 0) {
            throw new BadRequestException("Redeemed points must be greater than zero");
        }

        lockBalance(driverProfile);
        if (driverProfile.getRewardPointBalance() < request.getPoints()) {
            throw new ConflictException("NOT_ENOUGH_POINTS", "Not enough driver points to redeem");
        }

        Venue venue = venues.find(request.getVenueId());

        if (!venue.isAcceptsDriverPoints()) {
            throw new ConflictException("This venue does not accept driver points");
        }

        driverProfile.setRewardPointBalance(driverProfile.getRewardPointBalance() - request.getPoints());
        driverProfile.setTotalRewardPointsSpent(driverProfile.getTotalRewardPointsSpent() + request.getPoints());
        driverProfileRepository.save(driverProfile);

        DriverPointTransaction transaction = new DriverPointTransaction();
        transaction.setDriverProfile(driverProfile);
        transaction.setVenue(venue);
        transaction.setType(DriverPointTransactionType.VENUE_REDEMPTION);
        transaction.setPointsDelta(-request.getPoints());
        transaction.setNote(request.getNote() != null && !request.getNote().isBlank()
                ? request.getNote()
                : "Venue redemption at " + venue.getName());
        driverPointTransactionRepository.save(transaction);
        return DriverService.toResponse(driverProfile);
    }

    /** Bakiye okunup yazılana kadar satır kilitli ve güncel: aynı puan iki kez harcanamaz ya da kaybolmaz. */
    private void lockBalance(DriverProfile driverProfile) {
        entityManager.refresh(driverProfile, LockModeType.PESSIMISTIC_WRITE);
    }
}
