package com.digitalqueue.api.dto;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record AssignCounterRequest(@NotNull UUID counterId) {}