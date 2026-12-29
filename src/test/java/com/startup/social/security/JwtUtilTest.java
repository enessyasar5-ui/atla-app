package com.startup.social.security;

import com.nimbusds.jose.CompressionAlgorithm;
import com.nimbusds.jose.EncryptionMethod;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWEAlgorithm;
import com.nimbusds.jose.JWEHeader;
import com.nimbusds.jose.JWEObject;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.Payload;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.RSAEncrypter;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.Test;

import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtUtilTest {

    private static final String STRONG = "test-only-secret-0123456789-abcdefghijklmnopqrstuvwxyz-XYZ";

    @Test
    void refusesTheWellKnownDefaultSecretInEveryProfile() {
        assertThrows(IllegalStateException.class,
                () -> new JwtUtil("change-me-please-change-me-please-1234567890", 24, ""));
        assertThrows(IllegalStateException.class,
                () -> new JwtUtil("change-me-please-change-me-please-1234567890", 24, "prod"));
    }

    @Test
    void refusesMissingOrShortSecret() {
        assertThrows(IllegalStateException.class, () -> new JwtUtil("", 24, ""));
        assertThrows(IllegalStateException.class, () -> new JwtUtil(null, 24, ""));
        assertThrows(IllegalArgumentException.class, () -> new JwtUtil("too-short", 24, ""));
    }

    @Test
    void issuedTokenVerifiesAndCarriesTheEmail() {
        JwtUtil jwt = new JwtUtil(STRONG, 24, "");
        String token = jwt.generateToken("demo@example.com");
        assertTrue(jwt.isTokenValid(token));
        assertEquals("demo@example.com", jwt.extractEmail(token));
    }

    @Test
    void rejectsTamperedTokensAndTokensSignedWithAnotherKey() {
        JwtUtil jwt = new JwtUtil(STRONG, 24, "");
        String token = jwt.generateToken("demo@example.com");
        String tampered = token.substring(0, token.length() - 3) + (token.endsWith("A") ? "BBB" : "AAA");
        assertFalse(jwt.isTokenValid(tampered));

        JwtUtil attacker = new JwtUtil("another-secret-0123456789-abcdefghijklmnopqrstuvwxyz-QQQ", 24, "");
        assertFalse(jwt.isTokenValid(attacker.generateToken("admin@example.com")));
    }

    /** Token elle imzalanir: ayni anahtar ve algoritma, yalnizca suresi farkli. */
    @Test
    void expiredTokenIsRejectedAtOnce() throws JOSEException {
        JwtUtil jwt = new JwtUtil(STRONG, 24, "");
        assertTrue(jwt.isTokenValid(signed(Instant.now().plusSeconds(60))));
        assertFalse(jwt.isTokenValid(signed(Instant.now().minusSeconds(3600))));
        assertFalse(jwt.isTokenValid(signed(Instant.now().minusSeconds(5))), "sure dolunca tolerans yok");
    }

    /** CVE-2026-142242: kucuk ama acilinca dev gibi buyuyen sifreli token. Hic acilmadan reddedilmeli. */
    @Test
    void encryptedCompressedTokenIsRejected() throws JOSEException, NoSuchAlgorithmException {
        KeyPairGenerator keys = KeyPairGenerator.getInstance("RSA");
        keys.initialize(2048);
        JWEObject bomb = new JWEObject(
                new JWEHeader.Builder(JWEAlgorithm.RSA_OAEP_256, EncryptionMethod.A256GCM)
                        .compressionAlgorithm(CompressionAlgorithm.DEF).build(),
                new Payload(new byte[20_000_000]));
        bomb.encrypt(new RSAEncrypter((RSAPublicKey) keys.generateKeyPair().getPublic()));
        String token = bomb.serialize();
        assertTrue(token.length() < 100_000, "token kucuk: " + token.length());

        assertFalse(new JwtUtil(STRONG, 24, "").isTokenValid(token));
    }

    private static String signed(Instant expires) throws JOSEException {
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS384), new JWTClaimsSet.Builder().subject("demo@example.com")
                .issueTime(Date.from(expires.minusSeconds(7200))).expirationTime(Date.from(expires)).build());
        jwt.sign(new MACSigner(STRONG));
        return jwt.serialize();
    }
}
