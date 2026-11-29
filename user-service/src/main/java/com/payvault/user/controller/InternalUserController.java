package com.payvault.user.controller;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.payvault.user.dto.UserProfileRequest;
import com.payvault.user.dto.UserProfileResponse;
import com.payvault.user.dto.UserStatusResponse;
import com.payvault.user.exception.InternalServiceUnavailableException;
import com.payvault.user.service.UserProfileService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/users/internal")
public class InternalUserController {

    private final UserProfileService userProfileService;
    private final String internalToken;

    public InternalUserController(
            UserProfileService userProfileService,
            @Value("${payvault.internal.token:}") String internalToken) {
        this.userProfileService = userProfileService;
        this.internalToken = internalToken;
    }

    @PostMapping
    public ResponseEntity<UserProfileResponse> provision(
            @Valid @RequestBody UserProfileRequest request,
            @RequestHeader(value = "X-Internal-Token", required = false)
            String suppliedToken) {
        verifyInternalToken(suppliedToken);
        return ResponseEntity.ok(UserProfileResponse.from(
                userProfileService.provision(request)
        ));
    }

    @GetMapping("/{userId}/status")
    public ResponseEntity<UserStatusResponse> status(
            @PathVariable Long userId,
            @RequestHeader(value = "X-Internal-Token", required = false)
            String suppliedToken) {
        verifyInternalToken(suppliedToken);
        var profile = userProfileService.findById(userId);
        return ResponseEntity.ok(new UserStatusResponse(
                profile.getUserId(),
                profile.isActive()
        ));
    }

    private void verifyInternalToken(String suppliedToken) {
        if (internalToken.isBlank()) {
            throw new InternalServiceUnavailableException();
        }
        if (suppliedToken == null || !MessageDigest.isEqual(
                internalToken.getBytes(StandardCharsets.UTF_8),
                suppliedToken.getBytes(StandardCharsets.UTF_8))) {
            throw new AccessDeniedException("Internal service access is required");
        }
    }
}
