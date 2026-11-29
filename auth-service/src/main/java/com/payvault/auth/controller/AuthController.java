package com.payvault.auth.controller;

import com.payvault.auth.dto.LoginRequest;
import com.payvault.auth.dto.SignupRequest;
import com.payvault.auth.dto.UserResponse;
import com.payvault.auth.entity.User;
import com.payvault.auth.exception.NotFoundException;
import com.payvault.auth.service.AuthService;
import com.payvault.auth.service.JwtService;
import com.payvault.auth.service.RateLimitService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
@SecurityRequirement(name = "bearerAuth")
public class AuthController {

    private final AuthService authService;
    private final JwtService jwtService;
    private final RateLimitService rateLimitService;
    private final String adminEmails;

    public AuthController(
            AuthService authService,
            JwtService jwtService,
            RateLimitService rateLimitService,
            @Value("${payvault.admin.emails:}") String adminEmails) {

        this.authService = authService;
        this.jwtService = jwtService;
        this.rateLimitService = rateLimitService;
        this.adminEmails = adminEmails;
    }

    @GetMapping("/test")
    @Operation(security = {})
    public String test() {
        return "Auth Service is working through API Gateway!";
    }

    @PostMapping("/signup")
    @Operation(security = {})
    public ResponseEntity<String> signup(
            @Valid @RequestBody SignupRequest request) {

        String result = authService.signup(request);

        if (result.equals("Email already registered")) {
            return ResponseEntity.badRequest().body(result);
        }

        return ResponseEntity.ok(result);
    }

    @PostMapping("/admin/sync-users")
    public ResponseEntity<Map<String, Object>> synchronizeUsers(
            @RequestHeader(value = "Authorization", required = false)
            String authorization) {
        User caller = authService.requireByAuthorization(authorization);
        boolean administrator = Arrays.stream(adminEmails.split(","))
                .map(String::trim)
                .map(email -> email.toLowerCase(Locale.ROOT))
                .anyMatch(email -> !email.isEmpty()
                        && email.equals(caller.getEmail().toLowerCase(Locale.ROOT)));
        if (!administrator) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN, "Administrator access is required");
        }

        int synchronizedProfiles = authService.synchronizeRegisteredUsers();
        return ResponseEntity.ok(Map.of(
                "message", "Registered users synchronized",
                "synchronizedProfiles", synchronizedProfiles
        ));
    }

    @PostMapping("/login")
    @Operation(security = {})
    public ResponseEntity<?> login(
            @RequestBody LoginRequest request) {

        User user = authService.authenticate(
                request.getEmail(),
                request.getPassword()
        );

        if (user == null) {
            return ResponseEntity.badRequest().body("Invalid email or password");
        }

        String token = jwtService.generateToken(
                user.getEmail(),
                user.getId()
        );

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("message", "Login successful");
        body.put("token", token);
        body.put("user", UserResponse.from(user));

        return ResponseEntity.ok(body);
    }

    @GetMapping("/me")
    public UserResponse me(
            @RequestHeader(value = "Authorization", required = false)
            String authorization) {

        User user = authService.requireByAuthorization(authorization);
        return UserResponse.from(user);
    }

    @GetMapping("/users/by-email")
    public UserResponse findByEmail(
            @RequestParam String email,
            @RequestHeader(value = "Authorization", required = false)
            String authorization) {

        User caller = authService.requireByAuthorization(authorization);
        rateLimitService.consume(caller.getEmail());

        User match = authService.findByEmail(email)
                .orElseThrow(() -> new NotFoundException(
                        "No account was found for that email"
                ));

        return UserResponse.from(match);
    }
}
