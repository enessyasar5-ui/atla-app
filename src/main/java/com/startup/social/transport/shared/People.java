package com.startup.social.transport.shared;

import com.startup.social.entity.CompanyMembership;
import com.startup.social.entity.DriverApplicationStatus;
import com.startup.social.entity.DriverProfile;
import com.startup.social.entity.User;
import com.startup.social.exception.ForbiddenException;
import com.startup.social.repository.CompanyMembershipRepository;
import com.startup.social.repository.DriverProfileRepository;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** Ulaşım modüllerinin kişi soruları: hangi şirketin üyesi, onaylı sürücü mü. */
@Component
public class People {

    private final CompanyMembershipRepository memberships;
    private final DriverProfileRepository driverProfiles;

    public People(CompanyMembershipRepository memberships, DriverProfileRepository driverProfiles) {
        this.memberships = memberships;
        this.driverProfiles = driverProfiles;
    }

    public Optional<CompanyMembership> membership(User user) {
        return memberships.findFirstByUserIdAndActiveTrue(user.getId());
    }

    public Optional<DriverProfile> driverProfile(Long userId) {
        return Optional.ofNullable(driverProfiles.findByUserId(userId))
                .flatMap(optional -> optional);
    }

    public DriverProfile requireApprovedDriver(User user) {
        DriverProfile driverProfile = driverProfiles.findByUserId(user.getId())
                .orElseThrow(() -> new ForbiddenException("DRIVER_PROFILE_REQUIRED", "Approved driver profile is required to create a route"));

        if (driverProfile.getStatus() != DriverApplicationStatus.APPROVED) {
            throw new ForbiddenException("DRIVER_NOT_APPROVED", "Driver profile must be approved before publishing a route");
        }
        return driverProfile;
    }

    /** Verilen kullanicilardan sürücü profili ONAYLI olanlarin ID'leri. */
    public Set<Long> approvedDriverIds(Collection<Long> driverUserIds) {
        if (driverUserIds.isEmpty()) {
            return Set.of();
        }
        return driverProfiles.findAllByUser_IdIn(driverUserIds).stream()
                .filter(profile -> profile.getStatus() == DriverApplicationStatus.APPROVED)
                .map(profile -> profile.getUser().getId())
                .collect(Collectors.toSet());
    }
}
