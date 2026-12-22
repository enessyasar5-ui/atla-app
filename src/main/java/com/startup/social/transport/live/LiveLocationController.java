package com.startup.social.transport.live;

import com.startup.social.dto.TripLocationDTO;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.stereotype.Controller;

import java.security.Principal;

/** Sürücü /app/trip/{id}/location adresine yazar, yolcular /topic/trip/{id}/location adresini dinler. */
@Controller
class LiveLocationController {

    private final LiveTrips liveTrips;

    LiveLocationController(LiveTrips liveTrips) {
        this.liveTrips = liveTrips;
    }

    @MessageMapping("/trip/{tripId}/location")
    void moved(@DestinationVariable Long tripId, TripLocationDTO location, Principal principal) {
        if (principal != null) {
            liveTrips.moved(principal.getName(), tripId, location);
        }
    }
}
