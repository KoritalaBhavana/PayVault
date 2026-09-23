package com.payvault.gateway.security;

import java.io.IOException;
import java.util.Collections;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;

    public JwtAuthenticationFilter(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        // Debug: confirm that the Gateway filter is running
        System.out.println(
                ">>> Gateway JWT Filter reached: "
                        + request.getMethod()
                        + " "
                        + request.getRequestURI()
        );

        String authorizationHeader =
                request.getHeader("Authorization");

        String token = null;
        String username = null;

        // Check Authorization header
        if (authorizationHeader != null
                && authorizationHeader.startsWith("Bearer ")) {

            token = authorizationHeader.substring(7).trim();

            System.out.println(
                    ">>> Bearer token received by Gateway"
            );

            try {

                username = jwtService.extractUsername(token);

                System.out.println(
                        ">>> JWT username extracted: "
                                + username
                );

            } catch (Exception exception) {

                System.out.println(
                        ">>> JWT extraction failed: "
                                + exception.getMessage()
                );
            }

        } else {

            System.out.println(
                    ">>> No Bearer token found in request"
            );
        }

        // Authenticate the request
        if (username != null
                && SecurityContextHolder
                        .getContext()
                        .getAuthentication() == null
                && jwtService.isTokenValid(token)) {

            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(
                            username,
                            null,
                            Collections.emptyList()
                    );

            authentication.setDetails(
                    new WebAuthenticationDetailsSource()
                            .buildDetails(request)
            );

            SecurityContextHolder
                    .getContext()
                    .setAuthentication(authentication);

            System.out.println(
                    ">>> Gateway JWT authentication successful for: "
                            + username
            );

        } else if (username != null) {

            System.out.println(
                    ">>> JWT was extracted but authentication failed"
            );
        }

        // Continue request processing
        filterChain.doFilter(request, response);
    }
}