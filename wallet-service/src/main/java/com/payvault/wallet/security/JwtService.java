
package com.payvault.wallet.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.util.Date;
import java.util.Collection;

@Service
public class JwtService {

    private final SecretKey secretKey;

    public JwtService(@Value("${payvault.jwt.secret}") String encodedSecret) {
        byte[] keyBytes = Decoders.BASE64.decode(encodedSecret);
        if (keyBytes.length < 64) {
            throw new IllegalArgumentException(
                    "PAYVAULT_JWT_SECRET must be Base64 for at least 64 random bytes");
        }
        this.secretKey = Keys.hmacShaKeyFor(keyBytes);
    }

    // Extract email from JWT token
    public String extractUsername(String token) {

        Claims claims = Jwts.parser()
                .verifyWith(secretKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();

        return claims.getSubject();
    }

    public Long extractUserId(String token) {
        Object value = Jwts.parser()
                .verifyWith(secretKey)
                .build()
                .parseSignedClaims(token)
                .getPayload()
                .get("userId");

        if (value instanceof Number number) {
            return number.longValue();
        }

        return null;
    }

    // Check whether JWT token is valid
    public boolean isTokenValid(String token) {

        try {

            var signedClaims = Jwts.parser()
                    .verifyWith(secretKey)
                    .build()
                    .parseSignedClaims(token);
            Claims claims = signedClaims.getPayload();

            Date expiration = claims.getExpiration();
            Object userId = claims.get("userId");
            Object role = claims.get("role");
            Object roles = claims.get("roles");

            return "HS512".equals(signedClaims.getHeader().getAlgorithm())
                    && claims.getSubject() != null
                    && !claims.getSubject().isBlank()
                    && userId instanceof Number number
                    && number.longValue() > 0
                    && expiration != null
                    && expiration.after(new Date())
                    && (role == null || role instanceof String)
                    && validRoles(roles);
        } catch (JwtException | IllegalArgumentException exception) {
            return false;
        }
    }

    private boolean validRoles(Object roles) {
        return roles == null
                || roles instanceof Collection<?> values
                && values.stream().allMatch(String.class::isInstance);
    }
}