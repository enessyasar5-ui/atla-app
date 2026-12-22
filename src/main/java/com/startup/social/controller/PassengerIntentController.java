package com.startup.social.controller;

import jakarta.validation.Valid;

import com.startup.social.dto.PassengerIntentRequestDTO;
import com.startup.social.dto.PassengerIntentResponseDTO;
import com.startup.social.dto.RideRequestCreateRequestDTO;
import com.startup.social.dto.RideRequestResponseDTO;
import com.startup.social.entity.RideRequestStatus;
import com.startup.social.entity.User;
import com.startup.social.service.PassengerIntentService;
import com.startup.social.transport.request.RideRequests;
import com.startup.social.service.UserService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/intents")
public class PassengerIntentController {

    private final PassengerIntentService intentService;
    private final UserService userService;
    private final RideRequests rideRequests;

    public PassengerIntentController(PassengerIntentService intentService, UserService userService,
                                     RideRequests rideRequests) {
        this.intentService = intentService;
        this.userService = userService;
        this.rideRequests = rideRequests;
    }

    /** Yolcu niyetini oluşturur. Aktif sürücülere WebSocket push tetiklenir. */
    @PostMapping
    public ResponseEntity<PassengerIntentResponseDTO> createIntent(
            @RequestBody @Valid PassengerIntentRequestDTO request) {
        return ResponseEntity.ok(
                intentService.createIntent(userService.getCurrentUser(), request));
    }

    /** Yolcunun mevcut açık niyetini döner. */
    @GetMapping("/me")
    public ResponseEntity<PassengerIntentResponseDTO> getMyIntent() {
        return intentService.getMyOpenIntent(userService.getCurrentUser())
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.noContent().build());
    }

    /** Niyeti iptal eder. */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> cancelIntent(@PathVariable Long id) {
        intentService.cancelIntent(userService.getCurrentUser(), id);
        return ResponseEntity.noContent().build();
    }

    /**
     * Sürücü, yakındaki bir niyeti kabul eder → niyetin koordinatlarından
     * onaylı (APPROVED) bir RideRequest üretilir ve aktif rotaya eklenir.
     */
    @PostMapping("/{id}/accept")
    public ResponseEntity<RideRequestResponseDTO> acceptIntent(@PathVariable Long id) {
        User driver = userService.getCurrentUser();
        PassengerIntentService.AcceptancePlan plan = intentService.planDriverAcceptance(driver, id);

        RideRequestCreateRequestDTO dto = new RideRequestCreateRequestDTO();
        dto.setRouteOfferId(plan.routeOfferId());
        dto.setRequestedSeats(1);
        dto.setPickupLatitude(plan.pickupLatitude());
        dto.setPickupLongitude(plan.pickupLongitude());
        dto.setDestinationLatitude(plan.dropoffLatitude());
        dto.setDestinationLongitude(plan.dropoffLongitude());
        dto.setPickupName("Yakında yolcu binişi");
        dto.setDestinationName("Yakında yolcu inişi");

        // Yolcu adına PENDING oluştur, sürücü olarak APPROVED'a çek (mevcut mantık yeniden kullanılır).
        RideRequestResponseDTO created = rideRequests.create(plan.passenger(), dto);
        RideRequestResponseDTO approved = rideRequests.changeStatus(
                driver, created.getId(), RideRequestStatus.APPROVED);
        intentService.markAccepted(id, plan.routeOfferId());
        return ResponseEntity.ok(approved);
    }
}
