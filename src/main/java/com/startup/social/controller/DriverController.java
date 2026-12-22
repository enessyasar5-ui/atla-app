package com.startup.social.controller;

import com.startup.social.exception.EnumParam;

import jakarta.validation.Valid;

import com.startup.social.dto.DriverApplicationRequestDTO;
import com.startup.social.dto.DriverCommuteLocationRequestDTO;
import com.startup.social.dto.DriverPointRedemptionRequestDTO;
import com.startup.social.dto.DriverProfileResponseDTO;
import com.startup.social.entity.DriverApplicationStatus;
import com.startup.social.service.DriverService;
import com.startup.social.service.UserService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Locale;

import java.util.List;

@RestController
public class DriverController {

    private final DriverService driverService;
    private final UserService userService;

    public DriverController(DriverService driverService, UserService userService) {
        this.driverService = driverService;
        this.userService = userService;
    }

    @GetMapping("/api/drivers/me")
    public ResponseEntity<DriverProfileResponseDTO> myProfile() {
        return ResponseEntity.ok(driverService.getMyProfile(userService.getCurrentUser()));
    }

    @PostMapping("/api/drivers/applications")
    public ResponseEntity<DriverProfileResponseDTO> apply(@RequestBody @Valid DriverApplicationRequestDTO request) {
        return ResponseEntity.ok(driverService.apply(userService.getCurrentUser(), request));
    }

    /** Onay bekleyenler. Yol /api/admin altında olduğu için ROLE_ADMIN ister (SecurityConfig). */
    @GetMapping("/api/admin/driver-applications")
    public ResponseEntity<List<DriverService.PendingApplication>> pendingApplications() {
        return ResponseEntity.ok(driverService.pendingApplications());
    }

    @PatchMapping("/api/drivers/applications/{id}/status")
    public ResponseEntity<DriverProfileResponseDTO> updateStatus(@PathVariable Long id, @RequestParam String status) {
        DriverApplicationStatus nextStatus = EnumParam.parse(DriverApplicationStatus.class, status, "status");
        return ResponseEntity.ok(driverService.updateStatus(id, nextStatus));
    }

    @PostMapping("/api/drivers/me/point-redemptions")
    public ResponseEntity<DriverProfileResponseDTO> redeemPoints(@RequestBody @Valid DriverPointRedemptionRequestDTO request) {
        return ResponseEntity.ok(driverService.redeemPoints(userService.getCurrentUser(), request));
    }

    @PatchMapping("/api/drivers/me/commute-locations")
    public ResponseEntity<DriverProfileResponseDTO> updateCommuteLocations(@RequestBody @Valid DriverCommuteLocationRequestDTO request) {
        return ResponseEntity.ok(driverService.updateCommuteLocations(userService.getCurrentUser(), request));
    }
}
