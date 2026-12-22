package com.startup.social.transport.offer;

import java.time.LocalDateTime;

/** Etkinliğe giden bir sürüş (özellik: event-rides). Sürücünün yalnızca ilk adı gösterilir. */
public record EventRide(Long routeOfferId, String driverFirstName, LocalDateTime departureTime,
                        int remainingSeats, String originName, boolean active,
                        Double destinationLatitude, Double destinationLongitude) {
}
