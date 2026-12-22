package com.startup.social.driver;

import com.startup.social.account.PersonalData;
import com.startup.social.entity.DriverApplicationStatus;
import com.startup.social.entity.VehicleProfile;
import com.startup.social.repository.DriverProfileRepository;
import com.startup.social.entity.DriverProfile;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

@Component
class DriverData implements PersonalData {

    private final DriverProfileRepository profiles;

    DriverData(DriverProfileRepository profiles) {
        this.profiles = profiles;
    }

    @Override
    public String name() {
        return "driver";
    }

    @Override
    public Object export(Long userId) {
        return profiles.findByUserId(userId).map(DriverData::describe).orElse(null);
    }

    @Override
    public void forget(Long userId) {
        profiles.findByUserId(userId).ifPresent(profile -> {
            profile.setStatus(DriverApplicationStatus.SUSPENDED);
            profile.setLicenseNumber("silindi-" + profile.getId());
            profile.setApprovalNotes(null);
            profile.setReviewReason(null);
            profile.setHomeAddress(null);
            profile.setHomePlaceId(null);
            profile.setHomeLatitude(null);
            profile.setHomeLongitude(null);
            profile.setHomeSnappedLatitude(null);
            profile.setHomeSnappedLongitude(null);
            profile.setWorkAddress(null);
            profile.setWorkPlaceId(null);
            profile.setWorkLatitude(null);
            profile.setWorkLongitude(null);
            profile.setWorkSnappedLatitude(null);
            profile.setWorkSnappedLongitude(null);
            VehicleProfile vehicle = profile.getVehicleProfile();
            if (vehicle != null) {
                vehicle.setPlateNumber("silindi-" + vehicle.getId()); // plaka tekil: aynı araç yeniden kaydolabilsin
                vehicle.setInsurancePolicyNumber(null);
                vehicle.setBrandModel(null);
                vehicle.setColor(null);
            }
        });
    }

    private static Map<String, Object> describe(DriverProfile profile) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("status", profile.getStatus().name());
        data.put("licenseNumber", profile.getLicenseNumber());
        data.put("homeAddress", profile.getHomeAddress());
        data.put("homeLatitude", profile.getHomeLatitude());
        data.put("homeLongitude", profile.getHomeLongitude());
        data.put("workAddress", profile.getWorkAddress());
        data.put("workLatitude", profile.getWorkLatitude());
        data.put("workLongitude", profile.getWorkLongitude());
        data.put("rewardPointBalance", profile.getRewardPointBalance());
        VehicleProfile vehicle = profile.getVehicleProfile();
        if (vehicle != null) {
            data.put("plateNumber", vehicle.getPlateNumber());
            data.put("brandModel", vehicle.getBrandModel());
            data.put("color", vehicle.getColor());
            data.put("seatCount", vehicle.getSeatCount());
            data.put("insurancePolicyNumber", vehicle.getInsurancePolicyNumber());
        }
        return data;
    }
}
