package com.startup.social.transport.request;

import com.startup.social.transport.waiting.WaitingPassengers;
import jakarta.validation.Valid;

import com.startup.social.dto.PassengerIntentRequestDTO;
import com.startup.social.dto.PassengerIntentResponseDTO;
import com.startup.social.dto.RideRequestResponseDTO;
import com.startup.social.transport.request.RideRequests;
import com.startup.social.service.UserService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/intents")
class WaitingController {

    private final WaitingPassengers waiting;
    private final UserService userService;
    private final RideRequests rideRequests;

    WaitingController(WaitingPassengers waiting, UserService userService,
                                     RideRequests rideRequests) {
        this.waiting = waiting;
        this.userService = userService;
        this.rideRequests = rideRequests;
    }

    /** Yolcu niyetini oluşturur. Aktif sürücülere WebSocket push tetiklenir. */
    @PostMapping
    public ResponseEntity<PassengerIntentResponseDTO> createIntent(
            @RequestBody @Valid PassengerIntentRequestDTO request) {
        return ResponseEntity.ok(
                waiting.ask(userService.getCurrentUser(), request));
    }

    /** Yolcunun mevcut açık niyetini döner. */
    @GetMapping("/me")
    public ResponseEntity<PassengerIntentResponseDTO> getMyIntent() {
        return waiting.mine(userService.getCurrentUser())
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.noContent().build());
    }

    /** Niyeti iptal eder. */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> cancelIntent(@PathVariable Long id) {
        waiting.cancel(userService.getCurrentUser(), id);
        return ResponseEntity.noContent().build();
    }

    /**
     * Sürücü, yakındaki bir niyeti kabul eder → niyetin koordinatlarından
     * onaylı (APPROVED) bir RideRequest üretilir ve aktif rotaya eklenir.
     */
    @PostMapping("/{id}/accept")
    public ResponseEntity<RideRequestResponseDTO> acceptIntent(@PathVariable Long id) {
        return ResponseEntity.ok(rideRequests.acceptWaiting(userService.getCurrentUser(), id));
    }
}
