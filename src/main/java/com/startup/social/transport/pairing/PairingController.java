package com.startup.social.transport.pairing;

import com.startup.social.account.Accounts;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/blocks")
class PairingController {

    record BlockRequest(@NotNull(message = "Yolculuk seçilmedi") Long rideRequestId) {
    }

    private final Pairing pairing;
    private final Accounts accounts;

    PairingController(Pairing pairing, Accounts accounts) {
        this.pairing = pairing;
        this.accounts = accounts;
    }

    @GetMapping
    ResponseEntity<List<Pairing.BlockedPerson>> mine() {
        return ResponseEntity.ok(pairing.blockedBy(accounts.current()));
    }

    @PostMapping
    ResponseEntity<Pairing.BlockedPerson> block(@RequestBody @Valid BlockRequest request) {
        return ResponseEntity.ok(pairing.block(accounts.current(), request.rideRequestId()));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void unblock(@PathVariable Long id) {
        pairing.unblock(accounts.current(), id);
    }
}
