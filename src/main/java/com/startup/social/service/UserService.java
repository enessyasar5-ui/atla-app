package com.startup.social.service;

import com.startup.social.transport.road.RoadSnapService;
import com.startup.social.transport.road.RoadSnapResult;
import com.startup.social.exception.BadRequestException;
import com.startup.social.exception.NotFoundException;
import com.startup.social.exception.ForbiddenException;
import com.startup.social.exception.UnauthorizedException;
import com.startup.social.exception.EnumParam;

import com.startup.social.dto.DriverCommuteLocationRequestDTO;
import com.startup.social.dto.MeResponseDTO;
import com.startup.social.entity.CompanyMembership;
import com.startup.social.entity.ContextType;
import com.startup.social.entity.DriverProfile;
import com.startup.social.entity.Subscription;
import com.startup.social.entity.User;
import com.startup.social.repository.CompanyMembershipRepository;
import com.startup.social.repository.DriverProfileRepository;
import com.startup.social.repository.SubscriptionRepository;
import com.startup.social.repository.UserRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Optional;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final CompanyMembershipRepository companyMembershipRepository;
    private final DriverProfileRepository driverProfileRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final RoadSnapService roadSnapService;

    public UserService(UserRepository userRepository,
                       CompanyMembershipRepository companyMembershipRepository,
                       DriverProfileRepository driverProfileRepository,
                       SubscriptionRepository subscriptionRepository,
                       RoadSnapService roadSnapService) {
        this.userRepository = userRepository;
        this.companyMembershipRepository = companyMembershipRepository;
        this.driverProfileRepository = driverProfileRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.roadSnapService = roadSnapService;
    }

    @Transactional(readOnly = true)
    public User getCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || authentication.getName() == null
                || "anonymousUser".equalsIgnoreCase(authentication.getName())) {
            throw new UnauthorizedException("Authenticated user not found");
        }

        return userRepository.findDetailedByEmail(authentication.getName())
                .orElseThrow(() -> new NotFoundException("User not found"));
    }

    @Transactional(readOnly = true)
    public MeResponseDTO getCurrentUserProfile() {
        return convertToMeDTO(getCurrentUser());
    }

    @Transactional
    public MeResponseDTO updateContext(String activeContext) {
        User user = getCurrentUser();
        ContextType contextType = EnumParam.parse(ContextType.class, activeContext, "activeContext");

        if (contextType == ContextType.COMPANY
                && !companyMembershipRepository.existsByUserIdAndActiveTrue(user.getId())) {
            throw new ForbiddenException("COMPANY_MEMBERSHIP_REQUIRED", "Company mode requires an active company membership");
        }

        user.setActiveContext(contextType);
        userRepository.save(user);
        return convertToMeDTO(user);
    }

    @Transactional
    public MeResponseDTO updateCommuteLocations(DriverCommuteLocationRequestDTO request) {
        User user = getCurrentUser();

        if (request.getHomeLatitude() != null && request.getHomeLongitude() != null) {
            validateCoordinate(request.getHomeLatitude(), request.getHomeLongitude(), "home");
            RoadSnapResult snappedHome = roadSnapService.snapToNearestRoad(request.getHomeLatitude(), request.getHomeLongitude());
            user.setHomeAddress(safeAddress(request.getHomeAddress(), "Ev"));
            user.setHomePlaceId(trimToNull(request.getHomePlaceId()));
            user.setHomeLatitude(request.getHomeLatitude());
            user.setHomeLongitude(request.getHomeLongitude());
            user.setHomeSnappedLatitude(snappedHome.latitude());
            user.setHomeSnappedLongitude(snappedHome.longitude());
        }

        if (request.getWorkLatitude() != null && request.getWorkLongitude() != null) {
            validateCoordinate(request.getWorkLatitude(), request.getWorkLongitude(), "work");
            RoadSnapResult snappedWork = roadSnapService.snapToNearestRoad(request.getWorkLatitude(), request.getWorkLongitude());
            user.setWorkAddress(safeAddress(request.getWorkAddress(), "Is"));
            user.setWorkPlaceId(trimToNull(request.getWorkPlaceId()));
            user.setWorkLatitude(request.getWorkLatitude());
            user.setWorkLongitude(request.getWorkLongitude());
            user.setWorkSnappedLatitude(snappedWork.latitude());
            user.setWorkSnappedLongitude(snappedWork.longitude());
        }

        return convertToMeDTO(userRepository.save(user));
    }

    private void validateCoordinate(double latitude, double longitude, String label) {
        if (latitude < -90 || latitude > 90 || longitude < -180 || longitude > 180) {
            throw new BadRequestException("Invalid " + label + " coordinate");
        }
    }

    private String safeAddress(String address, String fallback) {
        String trimmedAddress = trimToNull(address);
        return trimmedAddress != null ? trimmedAddress : fallback;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private MeResponseDTO convertToMeDTO(User user) {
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

        Optional<Subscription> activeSubscription = subscriptionRepository
                .findFirstByUserIdAndStatusOrderByEndDateDesc(user.getId(), "ACTIVE")
                .filter(subscription -> subscription.getEndDate().isAfter(java.time.LocalDateTime.now()));
        dto.setSubscriptionStatus(activeSubscription.map(Subscription::getStatus).orElse("INACTIVE"));
        dto.setSubscriptionEndDate(activeSubscription.map(Subscription::getEndDate).orElse(null));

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
