package com.startup.social.transport.request;

import com.startup.social.entity.RideRequest;
import com.startup.social.entity.User;
import com.startup.social.exception.NotFoundException;
import com.startup.social.repository.RideRequestRepository;
import com.startup.social.transport.pairing.SharedRides;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

@Component
class RideHistory implements SharedRides, RideLookup {

    private final RideRequestRepository rides;

    RideHistory(RideRequestRepository rides) {
        this.rides = rides;
    }

    @Override
    public Map<Long, Integer> completedWithDrivers(Long passengerId, LocalDateTime since) {
        Map<Long, Integer> counts = new HashMap<>();
        rides.driversOfCompletedRides(passengerId, since).forEach(driverId -> counts.merge(driverId, 1, Integer::sum));
        return counts;
    }

    @Override
    public Optional<User> otherPerson(Long userId, Long rideRequestId) {
        return rides.findById(rideRequestId).flatMap(ride -> otherPerson(ride, userId));
    }

    @Override
    public RideRequest find(Long rideRequestId) {
        return rides.findById(rideRequestId).orElseThrow(() -> new NotFoundException("Ride request not found"));
    }

    @Override
    public List<RideRequest> of(Long userId) {
        return Stream.concat(rides.findAllByPassengerIdOrderByCreatedAtDesc(userId).stream(),
                rides.findAllByRouteOffer_Driver_IdOrderByCreatedAtDesc(userId).stream()).toList();
    }

    private static Optional<User> otherPerson(RideRequest ride, Long userId) {
        User passenger = ride.getPassenger();
        User driver = ride.getRouteOffer().getDriver();
        if (passenger.getId().equals(userId)) {
            return Optional.of(driver);
        }
        return driver.getId().equals(userId) ? Optional.of(passenger) : Optional.empty();
    }
}
