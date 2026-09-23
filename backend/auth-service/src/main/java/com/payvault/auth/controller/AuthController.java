
package com.payvault.auth.controller;

import com.payvault.auth.dto.SignupRequest;
import com.payvault.auth.dto.LoginRequest;
import com.payvault.auth.service.AuthService;
import com.payvault.auth.service.JwtService;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final JwtService jwtService;

    public AuthController(
            AuthService authService,
            JwtService jwtService) {

        this.authService = authService;
        this.jwtService = jwtService;
    }

    @GetMapping("/test")
    public String test() {

        return "Auth Service is working through API Gateway!";
    }

    @PostMapping("/signup")
    public ResponseEntity<String> signup(
            @RequestBody SignupRequest request) {

        String result = authService.signup(request);

        if (result.equals("Email already registered")) {

            return ResponseEntity.badRequest().body(result);
        }

        return ResponseEntity.ok(result);
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(
            @RequestBody LoginRequest request) {

        String result = authService.login(
                request.getEmail(),
                request.getPassword()
        );

        if (result.equals("Invalid email or password")) {

            return ResponseEntity.badRequest().body(result);
        }

        String token = jwtService.generateToken(
                request.getEmail()
        );

        return ResponseEntity.ok(
                Map.of(
                        "message", "Login successful",
                        "token", token
                )
        );
    }
}