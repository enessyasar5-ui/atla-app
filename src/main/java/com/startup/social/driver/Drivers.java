package com.startup.social.driver;

import com.startup.social.dto.DriverApplicationRequestDTO;
import com.startup.social.dto.DriverCommuteLocationRequestDTO;
import com.startup.social.dto.DriverProfileResponseDTO;
import com.startup.social.entity.DriverApplicationStatus;
import com.startup.social.entity.DriverProfile;
import com.startup.social.entity.User;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Sürücüler ve araçları: başvuru, onay, inceleme. driver_profiles ve vehicle_profiles tablolarının sahibi. */
public interface Drivers {

    /** Yöneticinin karar vermesi için gerekenler; ev/iş adresi, telefon ve e-posta bilerek yok. */
    record PendingApplication(Long id, String fullName, String licenseNumber, String plateNumber, String brandModel,
                              String color, Integer seatCount, String insurancePolicyNumber, String reviewReason) {
    }

    DriverProfileResponseDTO mine(User user);

    DriverProfileResponseDTO apply(User user, DriverApplicationRequestDTO request);

    DriverProfileResponseDTO saveCommute(User user, DriverCommuteLocationRequestDTO request);

    /** Yönetici. */
    List<PendingApplication> pendingApplications();

    /** Yönetici. */
    DriverProfileResponseDTO decide(Long profileId, DriverApplicationStatus status);

    // --- diğer modüller için

    Optional<DriverProfile> profile(Long userId);

    boolean approved(Long userId);

    /** Verilen kullanıcılardan onaylı sürücü olanlar. */
    Set<Long> approvedAmong(Collection<Long> userIds);

    /** Bu sürücü profili bu e-postadaki kişinin mi? */
    boolean belongsTo(Long profileId, String email);

    /** Onaylı sürücüyü incelemeye alır; yönetici karar verene kadar eşleşmelerden çıkar. */
    void sendToReview(Long userId, String reason);
}
