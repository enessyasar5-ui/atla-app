package com.startup.social.payment;

import com.startup.social.entity.PaymentTransaction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.math.BigDecimal;

/**
 * Ödeme sağlayıcısına iade isteği. Varsayılan: gerçek para hareketi yok, bu yüzden "iade edilmedi" (false) döner.
 * iyzico canlı anahtarları gelince bu arayüzü uygulayan bir @Component (iyzico Refund API) eklenir;
 * varsayılan o zaman devre dışı kalır. Bkz. docs/features/README.md → reservation-cancel.
 */
public interface RefundGateway {

    /** @return sağlayıcı iadeyi kabul ettiyse true */
    boolean refund(PaymentTransaction transaction, BigDecimal amount);

    @Configuration
    class DefaultRefundGatewayConfig {

        private static final Logger LOGGER = LoggerFactory.getLogger(RefundGateway.class);

        @Bean
        @ConditionalOnMissingBean(RefundGateway.class)
        RefundGateway notConfiguredRefundGateway() {
            return (transaction, amount) -> {
                LOGGER.error("REFUND NOT SENT: transaction {} amount {} (no payment provider configured)",
                        transaction.getId(), amount);
                return false;
            };
        }
    }
}
