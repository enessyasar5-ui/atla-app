package com.startup.social.feature.push;

import com.startup.social.account.PersonalData;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

@Component
class PushData implements PersonalData {

    private final PushSubscriptionRepository devices;

    PushData(PushSubscriptionRepository devices) {
        this.devices = devices;
    }

    @Override
    public String name() {
        return "notificationDevices";
    }

    @Override
    public Object export(Long userId) {
        return devices.findAllByUser_Id(userId).stream()
                .map(device -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("createdAt", device.getCreatedAt());
                    return row;
                })
                .toList();
    }

    @Override
    public void forget(Long userId) {
        devices.deleteAll(devices.findAllByUser_Id(userId));
    }
}
