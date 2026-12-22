package com.startup.social.dto;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
public class PaymentWebhookRequestDTO {
    private String conversationId;
    private String status;
    private String providerPaymentId;
    /** Sağlayıcının tahsil ettiğini söylediği tutar; SUCCEEDED için zorunlu, bizdeki tutarla aynı olmalı. */
    private BigDecimal paidPrice;
}
