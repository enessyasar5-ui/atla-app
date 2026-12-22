package com.startup.social.transport.live;

import com.startup.social.dto.TripLocationDTO;

import java.time.Instant;
import java.util.Optional;

/**
 * Süren seferin canlı konumu: yolcuya haritada gösterilir, yaklaşınca ve yoldan ayrılınca haber verilir.
 * Yalnızca bellekte tutulur, veritabanına yazılmaz.
 */
public interface LiveTrips {

    record LiveLocation(double latitude, double longitude, Instant at) {
    }

    /** Sürücünün telefonu yeni konum gönderdi. Yalnızca o seferin sürücüsünden kabul edilir, gerisi sessizce atılır. */
    void moved(String driverEmail, Long tripId, TripLocationDTO location);

    /** Son konum; 15 dakikadan eskiyse boş. */
    Optional<LiveLocation> latest(Long tripId);
}
