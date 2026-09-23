package com.payvault.user.security;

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

        String authorizationHeader =
                request.getHeader("Authorization");

        String token = null;
        String username = null;

        /*
         * Read Authorization header
         */
        if (authorizationHeader != null
                && authorizationHeader.startsWith("Bearer ")) {

            token = authorizationHeader.substring(7).trim();

            try {

                /*
                 * Extract username only after removing Bearer
                 */
                username = jwtService.extractUsername(token);

                System.out.println(
                        "JWT username: " + username
                );

            } catch (Exception exception) {

                System.out.println(
                        "JWT extraction failed: "
                                + exception.getMessage()
                );
            }
        }

        /*
         * Set authentication if token is valid
         */
        if (username != null
                && SecurityContextHolder.getContext()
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

            SecurityContextHolder.getContext()
                    .setAuthentication(authentication);

            System.out.println(
                    "JWT authentication successful for: "
                            + username
            );
        }

        /*
         * Continue the request
         */
        filterChain.doFilter(request, response);
    }
}