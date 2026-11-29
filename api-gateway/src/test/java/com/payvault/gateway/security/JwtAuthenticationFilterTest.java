package com.payvault.gateway.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.Map;

import javax.crypto.SecretKey;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import com.payvault.gateway.JwtTestSecret;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;

class JwtAuthenticationFilterTest {

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void validatesJwtAndPreservesAuthorizationHeaderForForwarding() throws Exception {
        String email = "rahul@example.test";
        String token = token(email, 11L);
        String authorization = "Bearer " + token;
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", authorization);
        MockHttpServletResponse response = new MockHttpServletResponse();
        JwtAuthenticationFilter filter =
                new JwtAuthenticationFilter(new JwtService(JwtTestSecret.value()));

        FilterChain chain = (servletRequest, servletResponse) -> {
            assertThat(((HttpServletRequest) servletRequest).getHeader("Authorization"))
                    .isEqualTo(authorization);
            assertThat(SecurityContextHolder.getContext().getAuthentication())
                    .isNotNull()
                    .satisfies(authentication -> {
                        assertThat(authentication.isAuthenticated()).isTrue();
                        assertThat(authentication.getName()).isEqualTo(email);
                        assertThat(authentication.getAuthorities()).isEmpty();
                    });
        };

        filter.doFilter(request, response, chain);
    }

    private String token(String email, long userId) {
        SecretKey key = Keys.hmacShaKeyFor(
                Base64.getDecoder().decode(JwtTestSecret.value()));
        Date now = Date.from(Instant.now());
        return Jwts.builder()
                .subject(email)
                .claim("userId", userId)
                .issuedAt(now)
                .expiration(Date.from(Instant.now().plusSeconds(3600)))
                .signWith(key)
                .compact();
    }
}
