package com.startup.social.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class SubscriptionCheckoutRequestDTO {
    @jakarta.validation.constraints.NotNull(message = "Plan zorunludur")
    private Long planId;
}
