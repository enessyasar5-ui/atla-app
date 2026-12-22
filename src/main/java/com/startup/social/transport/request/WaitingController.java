package com.startup.social.transport.request;

import com.startup.social.transport.waiting.WaitingPassengers;
import jakarta.validation.Valid;

import com.startup.social.dto.PassengerIntentRequestDTO;
import com.startup.social.dto.PassengerIntentResponseDTO;
import com.startup.social.dto.RideRequestResponseDTO;
import com.startup.social.transport.request.RideRequests;
import com.startup.social.account.Accounts;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/intents")
class WaitingController {

    private final WaitingPassengers waiting;
    private final Accounts accounts;
    private final RideRequests rideRequests;

    WaitingController(WaitingPassengers waiting, Accounts accounts,
                                     RideRequests rideRequests) {
        this.waiting = waiting;
        this.accounts = accounts;
        this.rideRequests = rideRequests;
    }

    /** Yolcu niyetini oluşturur. Aktif sürücülere WebSocket push tetiklenir. */
    @PostMapping
    public ResponseEntity<PassengerIntentResponseDTO> createIntent(
            @RequestBody @Valid PassengerIntentRequestDTO request) {
        return ResponseEntity.ok(
                waiting.ask(accounts.current(), request));
    }

    /** Yolcunun mevcut açık niyetini döner. */
    @GetMapping("/me")
    public ResponseEntity<PassengerIntentResponseDTO> getMyIntent() {
        return waiting.mine(accounts.current())
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.noContent().build());
    }

    /** Niyeti iptal eder. */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> cancelIntent(@PathVariable Long id) {
        waiting.cancel(accounts.current(), id);
        return ResponseEntity.noContent().build();
    }

    /**
     * Sürücü, yakındaki bir niyeti kabul eder → niyetin koordinatlarından
     * onaylı (APPROVED) bir RideRequest üretilir ve aktif rotaya eklenir.
     */
    @PostMapping("/{id}/accept")
    public ResponseEntity<RideRequestResponseDTO> acceptIntent(@PathVariable Long id) {
        return ResponseEntity.ok(rideRequests.acceptWaiting(accounts.current(), id));
    }
}
