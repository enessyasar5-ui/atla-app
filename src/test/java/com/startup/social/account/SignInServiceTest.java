package com.startup.social.account;

import com.startup.social.entity.User;
import com.startup.social.exception.ApiException;
import com.startup.social.exception.UnauthorizedException;
import com.startup.social.repository.UserRepository;
import com.startup.social.security.JwtUtil;
import com.startup.social.security.LoginRateLimiter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SignInServiceTest {

    private final UserRepository users = mock(UserRepository.class);
    private final PasswordEncoder passwords = mock(PasswordEncoder.class);
    private final JwtUtil tokens = mock(JwtUtil.class);
    private SignInService signIn;

    @BeforeEach
    void aKnownPerson() {
        when(passwords.encode(anyString())).thenReturn("kimsenin");
        signIn = new SignInService(users, passwords, tokens, new LoginRateLimiter(15, 1000), List.of(), 5, 3);
        User user = new User();
        user.setEmail("ada@example.com");
        user.setPassword("adanin");
        when(users.findByEmail("ada@example.com")).thenReturn(Optional.of(user));
        when(passwords.matches("dogru", "adanin")).thenReturn(true);
        when(tokens.generateToken("ada@example.com")).thenReturn("token");
    }

    @Test
    void anUnknownEmailTakesAsMuchWorkAsAWrongPassword() {
        assertThrows(UnauthorizedException.class, () -> signIn.login("yok@example.com", "dogru", "10.0.0.1"));
        verify(passwords, times(1)).matches("dogru", "kimsenin");
    }

    @Test
    void goodLoginsNeverUseUpTheLimit() {
        for (int i = 0; i < 20; i++) {
            assertEquals("token", signIn.login(" ADA@example.com ", "dogru", "10.0.0.1"));
        }
    }

    @Test
    void ownLoginsInBetweenDoNotResetTheLimitOfAnAddress() {
        for (int i = 0; i < 5; i++) {
            String victim = "kurban" + i + "@example.com";
            assertThrows(UnauthorizedException.class, () -> signIn.login(victim, "tahmin", "10.0.0.1"));
            if (i < 4) {
                signIn.login("ada@example.com", "dogru", "10.0.0.1");
            }
        }
        ApiException blocked = assertThrows(ApiException.class, () -> signIn.login("kurban9@example.com", "tahmin", "10.0.0.1"));
        assertEquals("TOO_MANY_ATTEMPTS", blocked.getCode());
        assertEquals("token", signIn.login("ada@example.com", "dogru", "10.0.0.2"));
    }
}
