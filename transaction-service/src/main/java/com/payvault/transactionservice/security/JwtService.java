package com.payvault.transactionservice.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;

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

    public boolean isTokenValid(String token) {
        try {
            Jws<Claims> parsed = parse(token);
            Object userId = parsed.getPayload().get("userId");
            return "HS512".equals(parsed.getHeader().getAlgorithm())
                    && parsed.getPayload().getSubject() != null
                    && !parsed.getPayload().getSubject().isBlank()
                    && userId instanceof Number number
                    && number.longValue() > 0;
        } catch (RuntimeException exception) {
            return false;
        }
    }

    public Long extractUserId(String token) {
        Object value = parse(token).getPayload().get("userId");
        if (value instanceof Number number && number.longValue() > 0) {
            return number.longValue();
        }
        return null;
    }

    public String extractSubject(String token) {
        return parse(token).getPayload().getSubject();
    }

    private Jws<Claims> parse(String token) {
        return Jwts.parser()
                .verifyWith(secretKey)
                .build()
                .parseSignedClaims(token);
    }
}
