package com.payvault.user.controller;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.payvault.user.dto.UserProfileRequest;
import com.payvault.user.dto.UserProfileResponse;
import com.payvault.user.dto.UserProfileUpdateRequest;
import com.payvault.user.security.UserPrincipal;
import com.payvault.user.service.UserProfileService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/users")
@SecurityRequirement(name = "bearerAuth")
public class UserController {

    private final UserProfileService userProfileService;

    public UserController(UserProfileService userProfileService) {
        this.userProfileService = userProfileService;
    }

    @GetMapping("/test")
    @Operation(security = {})
    public String test() {
        return "User Service is working through API Gateway!";
    }

    @GetMapping("/profile")
    public Map<String, String> getProfile(Authentication authentication) {
        return Map.of(
                "message", "JWT authentication successful",
                "username", authentication.getName()
        );
    }

    @PostMapping
    public ResponseEntity<UserProfileResponse> create(
            @Valid @RequestBody UserProfileRequest request,
            Authentication authentication) {
        requireAdmin(authentication);
        UserProfileResponse response =
                UserProfileResponse.from(userProfileService.provision(request));
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    public List<UserProfileResponse> getAll(Authentication authentication) {
        requireAdmin(authentication);
        return userProfileService.findAll().stream()
                .map(UserProfileResponse::from)
                .toList();
    }

    @GetMapping("/me")
    public UserProfileResponse getMe(Authentication authentication) {
        UserPrincipal principal = principal(authentication);
        return UserProfileResponse.from(
                userProfileService.findById(principal.getUserId())
        );
    }

    @PutMapping("/me")
    public UserProfileResponse updateMe(
            @Valid @RequestBody UserProfileUpdateRequest request,
            Authentication authentication) {
        UserPrincipal principal = principal(authentication);
        return UserProfileResponse.from(
                userProfileService.update(principal.getUserId(), request)
        );
    }

    @DeleteMapping("/me")
    public ResponseEntity<Void> deactivateMe(Authentication authentication) {
        UserPrincipal principal = principal(authentication);
        userProfileService.deactivate(principal.getUserId());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}")
    public UserProfileResponse getById(
            @PathVariable Long id,
            Authentication authentication) {
        requireOwnerOrAdmin(id, authentication);
        return UserProfileResponse.from(userProfileService.findById(id));
    }

    @PutMapping("/{id}")
    public UserProfileResponse update(
            @PathVariable Long id,
            @Valid @RequestBody UserProfileUpdateRequest request,
            Authentication authentication) {
        requireOwnerOrAdmin(id, authentication);
        return UserProfileResponse.from(userProfileService.update(id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deactivate(
            @PathVariable Long id,
            Authentication authentication) {
        requireOwnerOrAdmin(id, authentication);
        userProfileService.deactivate(id);
        return ResponseEntity.noContent().build();
    }

    private void requireOwnerOrAdmin(Long userId, Authentication authentication) {
        UserPrincipal principal = principal(authentication);
        if (!isAdmin(authentication) && !principal.getUserId().equals(userId)) {
            throw new AccessDeniedException("You may only access your own profile");
        }
    }

    private void requireAdmin(Authentication authentication) {
        if (!isAdmin(authentication)) {
            throw new AccessDeniedException("Administrator access is required");
        }
    }

    private boolean isAdmin(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_ADMIN"));
    }

    private UserPrincipal principal(Authentication authentication) {
        if (authentication.getPrincipal() instanceof UserPrincipal principal) {
            return principal;
        }
        throw new AccessDeniedException("Authenticated user identity is unavailable");
    }
}
