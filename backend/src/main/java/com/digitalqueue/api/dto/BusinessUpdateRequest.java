package com.digitalqueue.api.dto;

import com.digitalqueue.domain.VisitTiming;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record BusinessUpdateRequest(
        @NotBlank @Size(max = 80) String name,
        @NotNull VisitTiming timing
) {}
