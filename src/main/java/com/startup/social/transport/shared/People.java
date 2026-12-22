package com.startup.social.transport.shared;

import com.startup.social.driver.Drivers;
import com.startup.social.entity.CompanyMembership;
import com.startup.social.entity.DriverApplicationStatus;
import com.startup.social.entity.DriverProfile;
import com.startup.social.entity.User;
import com.startup.social.exception.ForbiddenException;
import com.startup.social.repository.CompanyMembershipRepository;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Optional;
import java.util.Set;

/** Ulaşım modüllerinin kişi soruları: hangi şirketin üyesi, onaylı sürücü mü. */
@Component
public class People {

    private final CompanyMembershipRepository memberships;
    private final Drivers drivers;

    public People(CompanyMembershipRepository memberships, Drivers drivers) {
        this.memberships = memberships;
        this.drivers = drivers;
    }

    public Optional<CompanyMembership> membership(User user) {
        return memberships.findFirstByUserIdAndActiveTrue(user.getId());
    }

    public Optional<DriverProfile> driverProfile(Long userId) {
        return drivers.profile(userId);
    }

    public DriverProfile requireApprovedDriver(User user) {
        DriverProfile driverProfile = drivers.profile(user.getId())
                .orElseThrow(() -> new ForbiddenException("DRIVER_PROFILE_REQUIRED", "Approved driver profile is required to create a route"));

        if (driverProfile.getStatus() != DriverApplicationStatus.APPROVED) {
            throw new ForbiddenException("DRIVER_NOT_APPROVED", "Driver profile must be approved before publishing a route");
        }
        return driverProfile;
    }

    public Set<Long> approvedDriverIds(Collection<Long> driverUserIds) {
        return drivers.approvedAmong(driverUserIds);
    }
}
