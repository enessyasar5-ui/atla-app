package com.startup.social.driver;

import com.startup.social.exception.EnumParam;

import jakarta.validation.Valid;

import com.startup.social.dto.DriverApplicationRequestDTO;
import com.startup.social.dto.DriverCommuteLocationRequestDTO;
import com.startup.social.dto.DriverPointRedemptionRequestDTO;
import com.startup.social.dto.DriverProfileResponseDTO;
import com.startup.social.entity.DriverApplicationStatus;
import com.startup.social.service.UserService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;


import java.util.List;

@RestController
class DriverController {

    private final Drivers drivers;
    private final DriverPoints points;
    private final UserService userService;

    DriverController(Drivers drivers, DriverPoints points, UserService userService) {
        this.drivers = drivers;
        this.points = points;
        this.userService = userService;
    }

    @GetMapping("/api/drivers/me")
    public ResponseEntity<DriverProfileResponseDTO> myProfile() {
        return ResponseEntity.ok(drivers.mine(userService.getCurrentUser()));
    }

    @PostMapping("/api/drivers/applications")
    public ResponseEntity<DriverProfileResponseDTO> apply(@RequestBody @Valid DriverApplicationRequestDTO request) {
        return ResponseEntity.ok(drivers.apply(userService.getCurrentUser(), request));
    }

    /** Onay bekleyenler. Yol /api/admin altında olduğu için ROLE_ADMIN ister (SecurityConfig). */
    @GetMapping("/api/admin/driver-applications")
    public ResponseEntity<List<Drivers.PendingApplication>> pendingApplications() {
        return ResponseEntity.ok(drivers.pendingApplications());
    }

    @PatchMapping("/api/drivers/applications/{id}/status")
    public ResponseEntity<DriverProfileResponseDTO> updateStatus(@PathVariable Long id, @RequestParam String status) {
        DriverApplicationStatus nextStatus = EnumParam.parse(DriverApplicationStatus.class, status, "status");
        return ResponseEntity.ok(drivers.decide(id, nextStatus));
    }

    @PostMapping("/api/drivers/me/point-redemptions")
    public ResponseEntity<DriverProfileResponseDTO> redeemPoints(@RequestBody @Valid DriverPointRedemptionRequestDTO request) {
        return ResponseEntity.ok(points.redeem(userService.getCurrentUser(), request));
    }

    @PatchMapping("/api/drivers/me/commute-locations")
    public ResponseEntity<DriverProfileResponseDTO> updateCommuteLocations(@RequestBody @Valid DriverCommuteLocationRequestDTO request) {
        return ResponseEntity.ok(drivers.saveCommute(userService.getCurrentUser(), request));
    }
}
