package com.startup.social.payment;

import com.startup.social.entity.PaymentTransaction;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertFalse;

class RefundGatewayTest {

    @Test
    void theStandInNeverSaysThatMoneyWasSent() {
        RefundGateway standIn = new RefundGateway.DefaultRefundGatewayConfig().notConfiguredRefundGateway();
        assertFalse(standIn.refund(new PaymentTransaction(), BigDecimal.TEN));
    }
}
