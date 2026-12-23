package com.startup.social.feature.push;

import com.startup.social.config.FeatureFlags;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.security.KeyPairGenerator;
import java.security.interfaces.ECPrivateKey;
import java.security.spec.ECGenParameterSpec;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PushServiceTest {

    @Test
    void aBrokenPhoneNeverStopsTheRide() throws Exception {
        PushSubscription broken = new PushSubscription();
        broken.setEndpoint("https://push.example.invalid/x");
        broken.setP256dh("not a key");
        broken.setAuth("not a secret");
        PushSubscriptionRepository repository = mock(PushSubscriptionRepository.class);
        when(repository.findAllByUser_Id(any())).thenReturn(List.of(broken));
        FeatureFlags flags = mock(FeatureFlags.class);
        when(flags.isEnabled("push")).thenReturn(true);

        PushService pushes = new PushService(repository, flags, new ObjectMapper(), "public", newPrivateKey(), "mailto:test@example.com");
        assertTrue(pushes.configured());
        assertDoesNotThrow(() -> pushes.notifyUser(1L, "Sürücün yaklaşıyor", "Durağa çık", null, "x"));
        verify(repository).findAllByUser_Id(1L); // gerçekten göndermeyi denedi
    }

    private static String newPrivateKey() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(new ECGenParameterSpec("secp256r1"));
        byte[] number = ((ECPrivateKey) generator.generateKeyPair().getPrivate()).getS().toByteArray();
        byte[] key = new byte[32];
        byte[] tail = Arrays.copyOfRange(number, Math.max(0, number.length - 32), number.length);
        System.arraycopy(tail, 0, key, 32 - tail.length, tail.length);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(key);
    }
}
