package com.startup.social.account;

import com.startup.social.account.PersonalData;
import com.startup.social.entity.User;
import com.startup.social.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;
import java.time.LocalDateTime;
import java.util.UUID;

@Component
class AccountData implements PersonalData {

    private final UserRepository users;
    private final PasswordEncoder passwords;

    AccountData(UserRepository users, PasswordEncoder passwords) {
        this.users = users;
        this.passwords = passwords;
    }

    @Override
    public String name() {
        return "profile";
    }

    @Override
    public Object export(Long userId) {
        User user = users.findById(userId).orElseThrow();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("fullName", user.getFullName());
        data.put("email", user.getEmail());
        data.put("phone", user.getPhone());
        data.put("homeAddress", user.getHomeAddress());
        data.put("homeLatitude", user.getHomeLatitude());
        data.put("homeLongitude", user.getHomeLongitude());
        data.put("workAddress", user.getWorkAddress());
        data.put("workLatitude", user.getWorkLatitude());
        data.put("workLongitude", user.getWorkLongitude());
        data.put("emergencyContactName", user.getEmergencyContactName());
        data.put("emergencyContactPhone", user.getEmergencyContactPhone());
        data.put("inviteCode", user.getInviteCode());
        data.put("bonusPoints", user.getBonusPoints());
        data.put("noShowCount", user.getNoShowCount());
        return data;
    }

    @Override
    public void forget(Long userId) {
        User user = users.findById(userId).orElseThrow();
        user.setFullName("Silinmiş kullanıcı");
        user.setEmail("silindi-" + userId + "@atla.invalid"); // eski oturumlar da böylece geçersiz olur
        user.setPhone("-");
        user.setPassword(passwords.encode(UUID.randomUUID().toString()));
        user.setRole("USER");
        user.setHomeAddress(null);
        user.setHomePlaceId(null);
        user.setHomeLatitude(null);
        user.setHomeLongitude(null);
        user.setHomeSnappedLatitude(null);
        user.setHomeSnappedLongitude(null);
        user.setWorkAddress(null);
        user.setWorkPlaceId(null);
        user.setWorkLatitude(null);
        user.setWorkLongitude(null);
        user.setWorkSnappedLatitude(null);
        user.setWorkSnappedLongitude(null);
        user.setEmergencyContactName(null);
        user.setEmergencyContactPhone(null);
        user.setInviteCode(null);
        user.setLocationConsentAt(null);
        user.setDeletionRequestedAt(null);
        user.setAnonymizedAt(LocalDateTime.now());
    }
}
