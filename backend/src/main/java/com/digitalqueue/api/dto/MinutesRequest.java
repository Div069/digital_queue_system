package com.digitalqueue.api.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record MinutesRequest(@NotNull @Min(1) @Max(240) Integer minutes) {}