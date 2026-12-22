package com.startup.social.transport.trip;

import com.startup.social.account.PersonalData;
import com.startup.social.entity.TripSession;
import com.startup.social.entity.TripSessionStatus;
import com.startup.social.repository.TripSessionRepository;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;
import java.time.LocalDateTime;

@Component
class TripData implements PersonalData {

    private final TripSessionRepository trips;

    TripData(TripSessionRepository trips) {
        this.trips = trips;
    }

    @Override
    public String name() {
        return "trips";
    }

    @Override
    public Object export(Long userId) {
        return trips.findAllByDriver_Id(userId).stream()
                .map(trip -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("startedAt", trip.getStartedAt());
                    row.put("endedAt", trip.getEndedAt());
                    return row;
                })
                .toList();
    }

    @Override
    public void forget(Long userId) {
        for (TripSession trip : trips.findAllByDriver_Id(userId)) {
            if (trip.getStatus() == TripSessionStatus.STARTED) {
                trip.setStatus(TripSessionStatus.ENDED);
                trip.setEndedAt(LocalDateTime.now());
            }
        }
    }
}
