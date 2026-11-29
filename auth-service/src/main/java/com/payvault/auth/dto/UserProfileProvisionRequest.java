package com.payvault.auth.dto;

public record UserProfileProvisionRequest(
        Long userId,
        String fullName,
        String email,
        String phoneNumber) {
}
