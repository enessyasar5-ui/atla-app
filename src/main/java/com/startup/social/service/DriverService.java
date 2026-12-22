package com.startup.social.service;

import com.startup.social.audit.Decisions;
import com.startup.social.notice.Notices;
import com.startup.social.transport.road.RoadSnapService;
import com.startup.social.transport.road.RoadSnapResult;
import com.startup.social.exception.BadRequestException;
import com.startup.social.exception.NotFoundException;
import com.startup.social.exception.ForbiddenException;
import com.startup.social.exception.ConflictException;

import com.startup.social.dto.DriverApplicationRequestDTO;
import com.startup.social.dto.DriverCommuteLocationRequestDTO;
import com.startup.social.dto.DriverPointRedemptionRequestDTO;
import com.startup.social.dto.DriverProfileResponseDTO;
import com.startup.social.entity.DriverApplicationStatus;
import com.startup.social.entity.DriverProfile;
import com.startup.social.entity.User;
import com.startup.social.entity.VehicleProfile;
import com.startup.social.repository.DriverProfileRepository;
import com.startup.social.repository.VehicleProfileRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class DriverService {

    private final DriverProfileRepository driverProfileRepository;
    private final VehicleProfileRepository vehicleProfileRepository;
    private final DriverPointService driverPointService;
    private final RoadSnapService roadSnapService;
    private final Decisions decisions;
    private final Notices notices;

    public DriverService(DriverProfileRepository driverProfileRepository,
                         VehicleProfileRepository vehicleProfileRepository,
                         DriverPointService driverPointService,
                         RoadSnapService roadSnapService,
                         Decisions decisions,
                         Notices notices) {
        this.driverProfileRepository = driverProfileRepository;
        this.vehicleProfileRepository = vehicleProfileRepository;
        this.driverPointService = driverPointService;
        this.roadSnapService = roadSnapService;
        this.decisions = decisions;
        this.notices = notices;
    }

    @Transactional
    public DriverProfileResponseDTO apply(User user, DriverApplicationRequestDTO request) {
        DriverProfile driverProfile = driverProfileRepository.findByUserId(user.getId())
                .orElseGet(() -> {
                    DriverProfile profile = new DriverProfile();
                    profile.setUser(user);
                    return profile;
                });
        if (request.getPlateNumber() != null
                && vehicleProfileRepository.plateTakenByOther(request.getPlateNumber().trim(), driverProfile.getId())) {
            throw new ConflictException("PLATE_IN_USE", "Bu plaka baska bir surucunun aracinda kayitli");
        }

        driverProfile.setLicenseNumber(request.getLicenseNumber());
        driverProfile.setCompanyOnly(request.isCompanyOnly());
        driverProfile.setManagedByCompany(request.isManagedByCompany());
        // Reddedilen ya da durdurulan sürücü yeniden başvurunca yönetici bunu bilsin; bekleyen inceleme nedeni de silinmesin.
        if (driverProfile.getStatus() == DriverApplicationStatus.REJECTED || driverProfile.getStatus() == DriverApplicationStatus.SUSPENDED) {
            driverProfile.setReviewReason("Yeniden başvurdu; önceki durum: " + driverProfile.getStatus());
        }
        driverProfile.setStatus(DriverApplicationStatus.PENDING_REVIEW);
        driverProfile.setApprovalNotes("Awaiting manual review");
        driverPointService.configureRewardProgram(driverProfile, request.getRewardPointsPerPassenger());
        driverProfile.setUpdatedAt(LocalDateTime.now());
        DriverProfile savedProfile = driverProfileRepository.save(driverProfile);

        VehicleProfile vehicleProfile = savedProfile.getVehicleProfile();
        if (vehicleProfile == null) {
            vehicleProfile = new VehicleProfile();
            vehicleProfile.setDriverProfile(savedProfile);
        }
        vehicleProfile.setPlateNumber(request.getPlateNumber());
        vehicleProfile.setSeatCount(request.getSeatCount());
        vehicleProfile.setVehicleType(request.getVehicleType());
        vehicleProfile.setBrandModel(request.getBrandModel());
        vehicleProfile.setColor(request.getColor());
        vehicleProfile.setInsurancePolicyNumber(request.getInsurancePolicyNumber());
        vehicleProfileRepository.save(vehicleProfile);

        savedProfile.setVehicleProfile(vehicleProfile);
        return toResponse(savedProfile);
    }

    @Transactional(readOnly = true)
    public DriverProfileResponseDTO getMyProfile(User user) {
        DriverProfile profile = driverProfileRepository.findByUserId(user.getId())
                .orElse(null);
        if (profile == null) {
            DriverProfileResponseDTO dto = new DriverProfileResponseDTO();
            dto.setStatus(DriverApplicationStatus.NOT_APPLIED.name());
            dto.setApprovalNotes("No driver application has been submitted yet");
            return dto;
        }
        return toResponse(profile);
    }

    /** Yöneticinin karar vermesi için gerekenler; ev/iş adresi, telefon ve e-posta bilerek yok. */
    public record PendingApplication(Long id, String fullName, String licenseNumber, String plateNumber, String brandModel,
                                     String color, Integer seatCount, String insurancePolicyNumber,
                                     String reviewReason) {
    }

    @Transactional(readOnly = true)
    public List<PendingApplication> pendingApplications() {
        return driverProfileRepository.findAllByStatusOrderByUpdatedAtAsc(DriverApplicationStatus.PENDING_REVIEW).stream()
                .map(profile -> {
                    VehicleProfile vehicle = profile.getVehicleProfile();
                    return new PendingApplication(profile.getId(), profile.getUser().getFullName(), profile.getLicenseNumber(),
                            vehicle == null ? null : vehicle.getPlateNumber(), vehicle == null ? null : vehicle.getBrandModel(),
                            vehicle == null ? null : vehicle.getColor(), vehicle == null ? null : vehicle.getSeatCount(),
                            vehicle == null ? null : vehicle.getInsurancePolicyNumber(), profile.getReviewReason());
                })
                .toList();
    }

    @Transactional
    public DriverProfileResponseDTO updateStatus(Long id, DriverApplicationStatus status) {
        DriverProfile profile = driverProfileRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Driver profile not found with id: " + id));
        profile.setStatus(status);
        profile.setUpdatedAt(LocalDateTime.now());
        profile.setApprovalNotes(status == DriverApplicationStatus.APPROVED
                ? "Driver approved"
                : "Driver status updated to " + status.name());
        decisions.record(Decisions.Action.DRIVER_STATUS, id, status.name());
        switch (status) {
            case APPROVED -> {
                profile.setReviewReason(null);
                notices.send(profile.getUser(), Notices.Kind.DRIVER_APPROVED);
            }
            case REJECTED -> notices.send(profile.getUser(), Notices.Kind.DRIVER_REJECTED);
            case SUSPENDED -> notices.send(profile.getUser(), Notices.Kind.DRIVER_SUSPENDED);
            default -> { }
        }
        return toResponse(driverProfileRepository.save(profile));
    }

    @Transactional
    public DriverProfileResponseDTO redeemPoints(User user, DriverPointRedemptionRequestDTO request) {
        return toResponse(driverPointService.redeemPoints(user, request));
    }

    @Transactional
    public DriverProfileResponseDTO updateCommuteLocations(User user, DriverCommuteLocationRequestDTO request) {
        DriverProfile profile = driverProfileRepository.findByUserId(user.getId())
                .orElseThrow(() -> new ForbiddenException("DRIVER_PROFILE_REQUIRED", "Driver profile is required before setting commute locations"));

        if (request.getHomeLatitude() != null && request.getHomeLongitude() != null) {
            validateCoordinate(request.getHomeLatitude(), request.getHomeLongitude(), "home");
            RoadSnapResult snappedHome = roadSnapService.snapToNearestRoad(request.getHomeLatitude(), request.getHomeLongitude());
            profile.setHomeAddress(safeAddress(request.getHomeAddress(), "Ev"));
            profile.setHomePlaceId(trimToNull(request.getHomePlaceId()));
            profile.setHomeLatitude(request.getHomeLatitude());
            profile.setHomeLongitude(request.getHomeLongitude());
            profile.setHomeSnappedLatitude(snappedHome.latitude());
            profile.setHomeSnappedLongitude(snappedHome.longitude());
        }

        if (request.getWorkLatitude() != null && request.getWorkLongitude() != null) {
            validateCoordinate(request.getWorkLatitude(), request.getWorkLongitude(), "work");
            RoadSnapResult snappedWork = roadSnapService.snapToNearestRoad(request.getWorkLatitude(), request.getWorkLongitude());
            profile.setWorkAddress(safeAddress(request.getWorkAddress(), "Is"));
            profile.setWorkPlaceId(trimToNull(request.getWorkPlaceId()));
            profile.setWorkLatitude(request.getWorkLatitude());
            profile.setWorkLongitude(request.getWorkLongitude());
            profile.setWorkSnappedLatitude(snappedWork.latitude());
            profile.setWorkSnappedLongitude(snappedWork.longitude());
        }

        profile.setUpdatedAt(LocalDateTime.now());
        return toResponse(driverProfileRepository.save(profile));
    }

    public DriverProfileResponseDTO toResponse(DriverProfile profile) {
        DriverProfileResponseDTO dto = new DriverProfileResponseDTO();
        dto.setId(profile.getId());
        dto.setStatus(profile.getStatus().name());
        dto.setLicenseNumber(profile.getLicenseNumber());
        dto.setCompanyOnly(profile.isCompanyOnly());
        dto.setManagedByCompany(profile.isManagedByCompany());
        dto.setRewardProgramEnabled(profile.isRewardProgramEnabled());
        dto.setRewardPointsPerPassenger(profile.getRewardPointsPerPassenger());
        dto.setRewardPointBalance(profile.getRewardPointBalance());
        dto.setTotalRewardPointsEarned(profile.getTotalRewardPointsEarned());
        dto.setTotalRewardPointsSpent(profile.getTotalRewardPointsSpent());
        dto.setApprovalNotes(profile.getApprovalNotes());
        dto.setHomeAddress(profile.getHomeAddress());
        dto.setHomePlaceId(profile.getHomePlaceId());
        dto.setHomeLatitude(profile.getHomeLatitude());
        dto.setHomeLongitude(profile.getHomeLongitude());
        dto.setHomeSnappedLatitude(profile.getHomeSnappedLatitude());
        dto.setHomeSnappedLongitude(profile.getHomeSnappedLongitude());
        dto.setWorkAddress(profile.getWorkAddress());
        dto.setWorkPlaceId(profile.getWorkPlaceId());
        dto.setWorkLatitude(profile.getWorkLatitude());
        dto.setWorkLongitude(profile.getWorkLongitude());
        dto.setWorkSnappedLatitude(profile.getWorkSnappedLatitude());
        dto.setWorkSnappedLongitude(profile.getWorkSnappedLongitude());
        if (profile.getVehicleProfile() != null) {
            dto.setPlateNumber(profile.getVehicleProfile().getPlateNumber());
            dto.setSeatCount(profile.getVehicleProfile().getSeatCount());
            dto.setVehicleType(profile.getVehicleProfile().getVehicleType());
            dto.setBrandModel(profile.getVehicleProfile().getBrandModel());
            dto.setColor(profile.getVehicleProfile().getColor());
            dto.setInsurancePolicyNumber(profile.getVehicleProfile().getInsurancePolicyNumber());
        }
        return dto;
    }

    private void validateCoordinate(double latitude, double longitude, String label) {
        if (latitude < -90 || latitude > 90 || longitude < -180 || longitude > 180) {
            throw new BadRequestException("Invalid " + label + " coordinate");
        }
    }

    private String safeAddress(String address, String fallback) {
        String trimmedAddress = trimToNull(address);
        return trimmedAddress == null ? fallback : trimmedAddress;
    }

    private String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
