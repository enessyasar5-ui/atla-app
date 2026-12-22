package com.startup.social.event;

import com.startup.social.dto.PaymentInitResponseDTO;
import com.startup.social.dto.ReservationResponseDTO;
import com.startup.social.account.Accounts;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
class ReservationController {

    private final Reservations reservations;
    private final Accounts accounts;

    ReservationController(Reservations reservations, Accounts accounts) {
        this.reservations = reservations;
        this.accounts = accounts;
    }

    @PostMapping("/api/reservations/events/{eventId}")
    public ResponseEntity<ReservationResponseDTO> makeReservation(
            @PathVariable Long eventId,
            @RequestParam(required = false) Long packageId,
            @RequestParam(required = false, defaultValue = "false") boolean byCar) {
        return ResponseEntity.ok(reservations.reserve(accounts.current(), eventId, packageId, byCar));
    }

    /** Rezervasyonu iptal et (özellik: reservation-cancel). */
    @PostMapping("/api/reservations/{id}/cancel")
    public ResponseEntity<ReservationResponseDTO> cancel(@PathVariable Long id) {
        return ResponseEntity.ok(reservations.cancel(accounts.current(), id));
    }

    /** Ödeme sayfasını açar. Adres, ön yüz değişmesin diye /api/payments altında kalır. */
    @PostMapping("/api/payments/checkout/init")
    public ResponseEntity<PaymentInitResponseDTO> startCheckout(@RequestParam Long reservationId) {
        return ResponseEntity.ok(reservations.startCheckout(accounts.current(), reservationId));
    }

    @GetMapping("/api/reservations")
    public ResponseEntity<List<ReservationResponseDTO>> getAll() {
        return ResponseEntity.ok(reservations.list(accounts.current()));
    }

    @GetMapping("/api/reservations/{id}")
    public ResponseEntity<ReservationResponseDTO> getById(@PathVariable Long id) {
        return ResponseEntity.ok(reservations.get(accounts.current(), id));
    }
}
