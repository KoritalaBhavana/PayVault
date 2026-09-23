
package com.payvault.user.controller;

import java.util.Map;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
public class UserController {

    // Public test endpoint
    @GetMapping("/test")
    public String test() {
        return "User Service is working through API Gateway!";
    }

    // Protected endpoint to test JWT authentication
    @GetMapping("/profile")
    public Map<String, String> getProfile(
            Authentication authentication) {

        String username = authentication.getName();

        return Map.of(
                "message", "JWT authentication successful",
                "username", username
        );
    }

    // Protected endpoint to test user ID routing
    @GetMapping("/{id}")
    public Map<String, Object> getUserById(
            @PathVariable Long id,
            Authentication authentication) {

        return Map.of(
                "message", "User endpoint accessed successfully",
                "requestedUserId", id,
                "loggedInUsername", authentication.getName()
        );
    }
}