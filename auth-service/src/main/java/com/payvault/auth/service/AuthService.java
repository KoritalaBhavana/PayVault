package com.payvault.auth.service;

import com.payvault.auth.dto.SignupRequest;
import com.payvault.auth.dto.UserProfileProvisionRequest;
import com.payvault.auth.entity.User;
import com.payvault.auth.exception.UnauthorizedException;
import com.payvault.auth.exception.UserServiceUnavailableException;
import com.payvault.auth.repository.UserRepository;
import com.payvault.auth.client.UserServiceClient;

import feign.FeignException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final JwtService jwtService;
    private final UserServiceClient userServiceClient;
    private final String internalToken;
    private final BCryptPasswordEncoder passwordEncoder;

    public AuthService(
            UserRepository userRepository,
            JwtService jwtService,
            UserServiceClient userServiceClient,
            @Value("${payvault.internal.token:}") String internalToken) {
        this.userRepository = userRepository;
        this.jwtService = jwtService;
        this.userServiceClient = userServiceClient;
        this.internalToken = internalToken;
        this.passwordEncoder = new BCryptPasswordEncoder();
    }

    @Transactional
    public String signup(SignupRequest request) {

        String email = normalizeEmail(request.getEmail());

        if (email == null
                || request.getFullName() == null
                || request.getFullName().isBlank()
                || request.getPassword() == null
                || request.getPassword().isBlank()) {
            throw new IllegalArgumentException("Full name, email, and password are required");
        }

        if (userRepository.findByEmailIgnoreCase(email).isPresent()) {
            return "Email already registered";
        }

        User user = new User();

        user.setFullName(request.getFullName().trim());
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(request.getPassword()));

        userRepository.saveAndFlush(user);

        provisionProfile(new UserProfileProvisionRequest(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                request.getPhoneNumber()
        ));

        return "User registered successfully";
    }

    @Transactional(readOnly = true)
    public int synchronizeRegisteredUsers() {
        requireInternalToken();
        List<User> users = userRepository.findAll();
        for (User user : users) {
            provisionProfile(new UserProfileProvisionRequest(
                    user.getId(),
                    user.getFullName(),
                    user.getEmail(),
                    null
            ));
        }
        return users.size();
    }

    public User authenticate(String email, String password) {

        if (email == null || password == null) {
            return null;
        }

        User user = userRepository.findByEmailIgnoreCase(email.trim()).orElse(null);

        if (user == null) {
            return null;
        }

        if (!passwordEncoder.matches(password, user.getPassword())) {
            return null;
        }

        return user;
    }

    public User requireByAuthorization(String authorizationHeader) {

        if (authorizationHeader == null || !authorizationHeader.startsWith("Bearer ")) {
            throw new UnauthorizedException("Authentication is required");
        }

        String token = authorizationHeader.substring(7).trim();

        if (!jwtService.isTokenValid(token)) {
            throw new UnauthorizedException("Your session is invalid or has expired");
        }

        String email = jwtService.extractUsername(token);

        return userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new UnauthorizedException(
                        "Your session is invalid or has expired"
                ));
    }

    public Optional<User> findByEmail(String email) {
        String normalized = normalizeEmail(email);
        if (normalized == null || !normalized.contains("@")) {
            throw new IllegalArgumentException("Enter a valid email address");
        }
        return userRepository.findByEmailIgnoreCase(normalized);
    }

    private String normalizeEmail(String email) {
        if (email == null) {
            return null;
        }
        String trimmed = email.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        return trimmed.toLowerCase(Locale.ROOT);
    }

    private void provisionProfile(UserProfileProvisionRequest request) {
        requireInternalToken();
        try {
            userServiceClient.provisionProfile(request, internalToken);
        } catch (FeignException exception) {
            throw new UserServiceUnavailableException(
                    "User profile service could not complete the request",
                    exception
            );
        }
    }

    private void requireInternalToken() {
        if (internalToken.isBlank()) {
            throw new UserServiceUnavailableException(
                    "Internal service authentication is not configured"
            );
        }
    }
}
