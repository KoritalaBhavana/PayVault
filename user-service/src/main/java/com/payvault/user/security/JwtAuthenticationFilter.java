package com.payvault.user.security;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import io.jsonwebtoken.JwtException;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final List<String> adminEmails;

    public JwtAuthenticationFilter(
            JwtService jwtService,
            @Value("${payvault.admin.emails:}") String adminEmails) {
        this.jwtService = jwtService;
        this.adminEmails = List.of(adminEmails.split(",")).stream()
                .map(String::trim)
                .filter(email -> !email.isEmpty())
                .map(email -> email.toLowerCase(Locale.ROOT))
                .toList();
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return "GET".equals(request.getMethod())
                && ("/actuator/health".equals(path)
                        || "/v3/api-docs".equals(path)
                        || path.startsWith("/v3/api-docs/"));
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        String authorizationHeader =
                request.getHeader("Authorization");

        String token = null;
        if (authorizationHeader != null
                && authorizationHeader.startsWith("Bearer ")) {
            token = authorizationHeader.substring(7).trim();
            try {
                if (jwtService.isTokenValid(token)) {
                    String email = jwtService.extractUsername(token);
                    Long userId = jwtService.extractUserId(token);
                    List<SimpleGrantedAuthority> authorities = new ArrayList<>();
                    if (adminEmails.contains(email.toLowerCase(Locale.ROOT))) {
                        authorities.add(new SimpleGrantedAuthority("ROLE_ADMIN"));
                    }
                    UserPrincipal principal =
                            new UserPrincipal(userId, email, authorities);
                    UsernamePasswordAuthenticationToken authentication =
                            new UsernamePasswordAuthenticationToken(
                                    principal, null, authorities);
                    authentication.setDetails(
                            new WebAuthenticationDetailsSource()
                                    .buildDetails(request));
                    SecurityContextHolder.getContext()
                            .setAuthentication(authentication);
                }
            } catch (JwtException | IllegalArgumentException exception) {
                SecurityContextHolder.clearContext();
            }
        }
        filterChain.doFilter(request, response);
    }
}