package com.digitalqueue.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record VerifyCodeRequest(@NotBlank @Size(min = 6, max = 12) String code) {}