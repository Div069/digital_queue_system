package com.digitalqueue.api.dto;

import com.digitalqueue.domain.BusinessType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record SignupRequest(
        @NotBlank(message = "Enter your invite code.") String inviteCode,
        @NotBlank @Pattern(
                regexp = "^[A-Za-z0-9._@-]{3,64}$",
                message = "Usernames are 3 to 64 letters, numbers or . _ @ -")
        String username,
        @NotNull @Size(min = 8, max = 72, message = "Use a password of 8 to 72 characters.") String password,
        @NotBlank @Size(max = 80) String businessName,
        @NotNull BusinessType type,
        @NotBlank @Size(max = 64) String timezone
) {}
