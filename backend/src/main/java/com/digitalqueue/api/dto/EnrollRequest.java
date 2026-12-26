package com.digitalqueue.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record EnrollRequest(
        @NotBlank @Size(max = 256) String displayName,
        @NotBlank @Pattern(regexp = "^\\+?[0-9]{10,15}$") String phone,
        @NotBlank @Size(max = 512) String serviceNote
) {}