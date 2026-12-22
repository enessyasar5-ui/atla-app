package com.startup.social.profile;

import com.startup.social.account.Accounts;
import com.startup.social.company.Companies;
import com.startup.social.transport.road.RoadSnapService;
import com.startup.social.transport.road.RoadSnapResult;
import com.startup.social.exception.BadRequestException;
import com.startup.social.exception.ForbiddenException;
import com.startup.social.exception.EnumParam;
import com.startup.social.dto.DriverCommuteLocationRequestDTO;
import com.startup.social.dto.MeResponseDTO;
import com.startup.social.entity.CompanyMembership;
import com.startup.social.entity.ContextType;
import com.startup.social.entity.DriverProfile;
import com.startup.social.entity.User;
import com.startup.social.subscription.Subscriptions;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.Optional;

@Service
class ProfileService implements Profiles {

    private final Accounts accounts;
    private final Companies companies;
    private final Subscriptions subscriptions;
    private final RoadSnapService roads;

    ProfileService(Accounts accounts, Companies companies, Subscriptions subscriptions, RoadSnapService roads) {
        this.accounts = accounts;
        this.companies = companies;
        this.subscriptions = subscriptions;
        this.roads = roads;
    }

    @Override
    public MeResponseDTO of(User user) {
        return describe(user);
    }

    @Override
    @Transactional
    public MeResponseDTO changeContext(User user, String context) {
        ContextType next = EnumParam.parse(ContextType.class, context, "activeContext");
        User locked = accounts.lock(user.getId());
        if (next == ContextType.COMPANY && !companies.isMember(user.getId())) {
            throw new ForbiddenException("COMPANY_MEMBERSHIP_REQUIRED", "Company mode requires an active company membership");
        }
        locked.setActiveContext(next);
        return describe(locked);
    }

    @Override
    @Transactional
    public MeResponseDTO saveCommute(User user, DriverCommuteLocationRequestDTO request) {
        // Yol servisi yavaş olabilir: kişi ancak o bittikten sonra kilitlenir.
        RoadSnapResult home = nearestRoad(request.getHomeLatitude(), request.getHomeLongitude(), "home");
        RoadSnapResult work = nearestRoad(request.getWorkLatitude(), request.getWorkLongitude(), "work");
        User locked = accounts.lock(user.getId());
        if (home != null) {
            locked.setHomeAddress(textOr(request.getHomeAddress(), "Ev"));
            locked.setHomePlaceId(textOr(request.getHomePlaceId(), null));
            locked.setHomeLatitude(request.getHomeLatitude());
            locked.setHomeLongitude(request.getHomeLongitude());
            locked.setHomeSnappedLatitude(home.latitude());
            locked.setHomeSnappedLongitude(home.longitude());
        }
        if (work != null) {
            locked.setWorkAddress(textOr(request.getWorkAddress(), "Is"));
            locked.setWorkPlaceId(textOr(request.getWorkPlaceId(), null));
            locked.setWorkLatitude(request.getWorkLatitude());
            locked.setWorkLongitude(request.getWorkLongitude());
            locked.setWorkSnappedLatitude(work.latitude());
            locked.setWorkSnappedLongitude(work.longitude());
        }
        return describe(locked);
    }

    private RoadSnapResult nearestRoad(Double latitude, Double longitude, String label) {
        if (latitude == null || longitude == null) {
            return null;
        }
        if (latitude < -90 || latitude > 90 || longitude < -180 || longitude > 180) {
            throw new BadRequestException("Invalid " + label + " coordinate");
        }
        return roads.snapToNearestRoad(latitude, longitude);
    }

    private static String textOr(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private MeResponseDTO describe(User user) {
        MeResponseDTO dto = new MeResponseDTO();
        dto.setId(user.getId());
        dto.setFullName(user.getFullName());
        dto.setEmail(user.getEmail());
        dto.setPhone(user.getPhone());
        dto.setRole(user.getRole());
        ContextType activeContext = user.getActiveContext() != null
                ? user.getActiveContext()
                : ContextType.INDIVIDUAL;
        dto.setActiveContext(activeContext.name());

        Optional<CompanyMembership> membership = user.getMemberships().stream()
                .filter(CompanyMembership::isActive)
                .findFirst();
        membership.ifPresent(companyMembership -> {
            dto.setCompanyId(companyMembership.getCompany().getId());
            dto.setCompanyName(companyMembership.getCompany().getName());
            dto.setDepartment(companyMembership.getDepartment());
            dto.setEmployeeTitle(companyMembership.getEmployeeTitle());
        });

        dto.setBonusPoints(user.getBonusPoints() == null ? 0 : user.getBonusPoints());
        Optional<DriverProfile> driverProfile = Optional.ofNullable(user.getDriverProfile());
        driverProfile.ifPresentOrElse(profile -> {
            dto.setDriverStatus(profile.getStatus().name());
            dto.setDriverRewardProgramEnabled(profile.isRewardProgramEnabled());
            dto.setDriverRewardPointBalance(profile.getRewardPointBalance());
            dto.setDriverRewardPointsPerPassenger(profile.getRewardPointsPerPassenger());
        }, () -> {
            dto.setDriverStatus("NOT_APPLIED");
            dto.setDriverRewardProgramEnabled(false);
            dto.setDriverRewardPointBalance(0);
            dto.setDriverRewardPointsPerPassenger(0);
        });

        Optional<java.time.LocalDateTime> subscribedUntil = subscriptions.activeUntil(user.getId());
        dto.setSubscriptionStatus(subscribedUntil.isPresent() ? "ACTIVE" : "INACTIVE");
        dto.setSubscriptionEndDate(subscribedUntil.orElse(null));

        dto.setHomeAddress(user.getHomeAddress());
        dto.setHomePlaceId(user.getHomePlaceId());
        dto.setHomeLatitude(user.getHomeLatitude());
        dto.setHomeLongitude(user.getHomeLongitude());
        dto.setHomeSnappedLatitude(user.getHomeSnappedLatitude());
        dto.setHomeSnappedLongitude(user.getHomeSnappedLongitude());
        dto.setWorkAddress(user.getWorkAddress());
        dto.setWorkPlaceId(user.getWorkPlaceId());
        dto.setWorkLatitude(user.getWorkLatitude());
        dto.setWorkLongitude(user.getWorkLongitude());
        dto.setWorkSnappedLatitude(user.getWorkSnappedLatitude());
        dto.setWorkSnappedLongitude(user.getWorkSnappedLongitude());
        return dto;
    }
}
