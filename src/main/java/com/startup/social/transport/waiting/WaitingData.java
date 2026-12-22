package com.startup.social.transport.waiting;

import com.startup.social.account.PersonalData;
import com.startup.social.repository.PassengerIntentRepository;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

@Component
class WaitingData implements PersonalData {

    private final PassengerIntentRepository intents;

    WaitingData(PassengerIntentRepository intents) {
        this.intents = intents;
    }

    @Override
    public String name() {
        return "waitingPlaces";
    }

    @Override
    public Object export(Long userId) {
        return intents.findAllByPassenger_Id(userId).stream()
                .map(intent -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("createdAt", intent.getCreatedAt());
                    row.put("pickupLatitude", intent.getPickupLatitude());
                    row.put("pickupLongitude", intent.getPickupLongitude());
                    row.put("dropoffLatitude", intent.getDropoffLatitude());
                    row.put("dropoffLongitude", intent.getDropoffLongitude());
                    row.put("status", intent.getStatus().name());
                    return row;
                })
                .toList();
    }

    @Override
    public void forget(Long userId) {
        intents.deleteAll(intents.findAllByPassenger_Id(userId));
    }
}
