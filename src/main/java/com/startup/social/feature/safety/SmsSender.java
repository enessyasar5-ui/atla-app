package com.startup.social.feature.safety;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * SMS gönderimi. Varsayılan: SMS gitmez, log'a "gönderilmedi" yazar.
 * Gerçek sağlayıcı (Netgsm, İleti Merkezi vb.) için bu arayüzü uygulayan bir @Component ekle;
 * o zaman varsayılan devre dışı kalır. Bkz. docs/features/README.md → trip-safety.
 */
public interface SmsSender {

    /** @return gerçekten gönderildiyse true (log modunda false) */
    boolean send(String phone, String message);

    @Configuration
    class DefaultSmsSenderConfig {

        private static final Logger LOGGER = LoggerFactory.getLogger(SmsSender.class);

        @Bean
        @ConditionalOnMissingBean(SmsSender.class)
        SmsSender loggingSmsSender() {
            return (phone, message) -> {
                String masked = phone == null || phone.length() < 4 ? "***" : "***" + phone.substring(phone.length() - 4);
                // Mesaj loglanmaz: içinde kişinin adı ve canlı konum linki var.
                LOGGER.warn("SMS provider not configured; SMS to {} NOT sent", masked);
                return false;
            };
        }
    }
}
