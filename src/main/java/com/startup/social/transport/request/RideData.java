package com.startup.social.transport.request;

import com.startup.social.entity.RideRequestStatus;
import com.startup.social.account.PersonalData;
import com.startup.social.entity.RideRequest;
import com.startup.social.feature.push.PushService;
import com.startup.social.repository.RideRequestRepository;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;
import java.time.LocalDateTime;

@Component
class RideData implements PersonalData {

    private final RideRequestRepository rides;
    private final PushService pushes;

    RideData(RideRequestRepository rides, PushService pushes) {
        this.rides = rides;
        this.pushes = pushes;
    }

    @Override
    public String name() {
        return "rideRequests";
    }

    @Override
    public Object export(Long userId) {
        return rides.findAllByPassengerIdOrderByCreatedAtDesc(userId).stream()
                .map(ride -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", ride.getId());
                    row.put("status", ride.getStatus().name());
                    row.put("createdAt", ride.getCreatedAt());
                    row.put("pickup", ride.getOriginStop().getName());
                    row.put("dropoff", ride.getDestinationStop().getName());
                    row.put("requestedPickupLatitude", ride.getRequestedPickupLatitude());
                    row.put("requestedPickupLongitude", ride.getRequestedPickupLongitude());
                    row.put("requestedDestinationLatitude", ride.getRequestedDestinationLatitude());
                    row.put("requestedDestinationLongitude", ride.getRequestedDestinationLongitude());
                    row.put("boardedAt", ride.getPassengerBoardedAt());
                    return row;
                })
                .toList();
    }

    @Override
    public void forget(Long userId) {
        for (RideRequest ride : rides.findAllByPassengerIdOrderByCreatedAtDesc(userId)) {
            ride.setRequestedPickupLatitude(null);
            ride.setRequestedPickupLongitude(null);
            ride.setRequestedDestinationLatitude(null);
            ride.setRequestedDestinationLongitude(null);
            close(ride);
        }
        for (RideRequest ride : rides.findAllByRouteOffer_Driver_IdOrderByCreatedAtDesc(userId)) {
            if (close(ride) && ride.getRouteOffer().getDepartureTime().isAfter(LocalDateTime.now())) {
                pushes.notifyUser(ride.getPassenger().getId(), "Yolculuğun iptal oldu", "Sürücü artık Atla'da değil. Başka bir sürücü seçebilirsin.",
                        "/transport", "ride-" + ride.getId());
            }
        }
    }

    private static boolean close(RideRequest ride) {
        boolean open = ride.getStatus() == RideRequestStatus.PENDING || ride.getStatus() == RideRequestStatus.APPROVED;
        if (open) {
            ride.setStatus(RideRequestStatus.CANCELLED);
        }
        return open;
    }
}
