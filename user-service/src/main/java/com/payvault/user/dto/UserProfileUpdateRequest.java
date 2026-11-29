package com.payvault.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UserProfileUpdateRequest(
        @NotBlank @Size(max = 120) String fullName,
        @Pattern(regexp = "^[+0-9() .-]{7,30}$") String phoneNumber) {
}
