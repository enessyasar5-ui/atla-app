package com.startup.social.security;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;

/** Giris token'i: yalnizca imzali (HMAC) token uretir ve kabul eder. Sifreli (JWE) ya da imzasiz token reddedilir. */
@Component
public class JwtUtil {

    /** application.properties'teki bilinen gelistirme varsayilani. Prod'da ASLA kullanilmamali. */
    private static final String INSECURE_DEFAULT_SECRET = "change-me-please-change-me-please-1234567890";

    private final MacAlgorithm algorithm;
    private final JwtEncoder encoder;
    private final JwtDecoder decoder;
    private final Duration lifetime;

    public JwtUtil(@Value("${app.jwt.secret}") String secret,
                   @Value("${app.jwt.expiration-hours:24}") long expirationHours,
                   @Value("${spring.profiles.active:}") String activeProfiles) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException(
                    "APP_JWT_SECRET ayarlanmamis. Uretmek icin: python scripts/generate-jwt-secret.py (ciktisini .env'ye ekle).");
        }
        if (secret.length() < 32) {
            throw new IllegalArgumentException("app.jwt.secret must be at least 32 characters long");
        }
        // Herkesin bildigi eski varsayilan anahtarla HICBIR ortamda acilma: bu anahtarla biri sahte token
        // uretip istedigi hesaba (admin dahil) girebilir. Eskiden yalnizca "prod" profilinde reddediliyordu,
        // ama Docker kurulumu bu profili acmadigi icin koruma fiilen calismiyordu.
        if (INSECURE_DEFAULT_SECRET.equals(secret)) {
            throw new IllegalStateException(
                    "Guvenli olmayan varsayilan JWT anahtari kullanilamaz. APP_JWT_SECRET'i guclu, rastgele bir degerle ayarlayin "
                            + "(python scripts/generate-jwt-secret.py).");
        }
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        this.algorithm = strongestFor(bytes.length);
        SecretKey key = new SecretKeySpec(bytes, "HmacSHA" + algorithm.getName().substring(2));
        this.encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        NimbusJwtDecoder nimbus = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(algorithm).build();
        // Varsayilan 60 saniyelik tolerans yok: suresi dolan token hemen gecersizdir.
        nimbus.setJwtValidator(new JwtTimestampValidator(Duration.ZERO));
        this.decoder = nimbus;
        this.lifetime = Duration.ofHours(expirationHours);
    }

    private static MacAlgorithm strongestFor(int keyBytes) {
        if (keyBytes >= 64) {
            return MacAlgorithm.HS512;
        }
        return keyBytes >= 48 ? MacAlgorithm.HS384 : MacAlgorithm.HS256;
    }

    public String generateToken(String email) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(email)
                .issuedAt(now)
                .expiresAt(now.plus(lifetime))
                .build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(algorithm).build(), claims)).getTokenValue();
    }

    public String extractEmail(String token) {
        return decoder.decode(token).getSubject();
    }

    public boolean isTokenValid(String token) {
        try {
            extractEmail(token);
            return true;
        } catch (JwtException | IllegalArgumentException e) {
            return false;
        }
    }
}
