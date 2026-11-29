package com.payvault.auth.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Base64;
import java.util.Date;
import java.time.Instant;
import java.util.Arrays;

import javax.crypto.SecretKey;

import org.junit.jupiter.api.Test;

import com.payvault.auth.JwtTestSecret;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

class JwtServiceTest {

    @Test
    void generatesHs512TokenWithSubjectAndNumericUserId() {
        JwtService jwtService = new JwtService(JwtTestSecret.value());
        SecretKey key = Keys.hmacShaKeyFor(
                Base64.getDecoder().decode(JwtTestSecret.value()));

        String token = jwtService.generateToken("rahul@example.test", 11L);
        var parsed = Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token);
        Claims claims = parsed.getPayload();

        assertThat(jwtService.isTokenValid(token)).isTrue();
        assertThat(jwtService.extractUsername(token)).isEqualTo("rahul@example.test");
        assertThat(jwtService.extractUserId(token)).isEqualTo(11L);
        assertThat(claims.get("role")).isNull();
        assertThat(parsed.getHeader().getAlgorithm()).isEqualTo("HS512");
    }

    @Test
    void rejectsExpiredTokensAndInvalidSignatures() {
        JwtService jwtService = new JwtService(JwtTestSecret.value());
        SecretKey correctKey = Keys.hmacShaKeyFor(
                Base64.getDecoder().decode(JwtTestSecret.value()));
        byte[] wrongBytes = new byte[64];
        Arrays.fill(wrongBytes, (byte) 7);
        SecretKey wrongKey = Keys.hmacShaKeyFor(wrongBytes);

        Instant now = Instant.now();
        String expired = Jwts.builder()
                .subject("expired@example.test")
                .claim("userId", 11L)
                .issuedAt(Date.from(now.minusSeconds(120)))
                .expiration(Date.from(now.minusSeconds(60)))
                .signWith(correctKey)
                .compact();
        String invalidSignature = Jwts.builder()
                .subject("signature@example.test")
                .claim("userId", 11L)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(600)))
                .signWith(wrongKey)
                .compact();

        assertThat(jwtService.isTokenValid(expired)).isFalse();
        assertThat(jwtService.isTokenValid(invalidSignature)).isFalse();
    }
}
