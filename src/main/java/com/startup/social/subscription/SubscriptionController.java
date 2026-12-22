package com.startup.social.subscription;

import jakarta.validation.Valid;

import com.startup.social.dto.SubscriptionPlanResponseDTO;
import com.startup.social.dto.SubscriptionCheckoutRequestDTO;
import com.startup.social.dto.SubscriptionCheckoutResponseDTO;
import com.startup.social.service.UserService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/subscriptions")
class SubscriptionController {

    private final Subscriptions subscriptions;
    private final UserService userService;

    SubscriptionController(Subscriptions subscriptions, UserService userService) {
        this.subscriptions = subscriptions;
        this.userService = userService;
    }

    @GetMapping("/plans")
    public ResponseEntity<List<SubscriptionPlanResponseDTO>> getPlans() {
        return ResponseEntity.ok(subscriptions.plans());
    }

    @PostMapping("/checkout/init")
    public ResponseEntity<SubscriptionCheckoutResponseDTO> initCheckout(@RequestBody @Valid SubscriptionCheckoutRequestDTO request) {
        return ResponseEntity.ok(subscriptions.startCheckout(userService.getCurrentUser(), request.getPlanId()));
    }
}
