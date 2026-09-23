package com.payvault.user.security;

import java.nio.charset.StandardCharsets;

import javax.crypto.SecretKey;

import org.springframework.stereotype.Service;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

@Service
public class JwtService {

    private final SecretKey secretKey;

    public JwtService() {

        /*
         * This secret must be exactly the same
         * in Auth Service and User Service.
         */

        String secret = "PayVaultSecretKeyForJWTAuthentication2026";

        this.secretKey = Keys.hmacShaKeyFor(
                secret.getBytes(StandardCharsets.UTF_8)
        );
    }

    /*
     * Extract email from JWT subject
     */
    public String extractUsername(String token) {

        return extractAllClaims(token).getSubject();
    }

    /*
     * Validate JWT signature and expiration
     */
    public boolean isTokenValid(String token) {

        try {

            extractAllClaims(token);

            return true;

        } catch (Exception exception) {

            System.out.println(
                    "JWT validation failed: "
                            + exception.getMessage()
            );

            return false;
        }
    }

    /*
     * Extract all JWT claims
     */
    private Claims extractAllClaims(String token) {

        return Jwts.parser()
                .verifyWith(secretKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}