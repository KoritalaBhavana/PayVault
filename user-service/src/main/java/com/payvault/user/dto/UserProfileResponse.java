package com.payvault.user.dto;

import java.time.Instant;

import com.payvault.user.entity.UserProfile;

public record UserProfileResponse(
        Long userId,
        String fullName,
        String email,
        String phoneNumber,
        Instant createdAt,
        Instant updatedAt,
        boolean active) {

    public static UserProfileResponse from(UserProfile profile) {
        return new UserProfileResponse(
                profile.getUserId(),
                profile.getFullName(),
                profile.getEmail(),
                profile.getPhoneNumber(),
                profile.getCreatedAt(),
                profile.getUpdatedAt(),
                profile.isActive()
        );
    }
}
