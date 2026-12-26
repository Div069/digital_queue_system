package com.digitalqueue.api.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record CounterCountRequest(@NotNull @Min(1) @Max(12) Integer count) {}