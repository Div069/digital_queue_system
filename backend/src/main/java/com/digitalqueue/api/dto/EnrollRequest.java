package com.digitalqueue.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

public record EnrollRequest(
        @NotBlank @Size(max = 256) String displayName,
        @NotBlank @Pattern(regexp = "^\\+?[0-9]{10,15}$", message = "Enter a mobile number of 10 to 15 digits.")
        String phone,
        @Size(max = 512) String serviceNote,
        @Size(max = 100) @Valid List<Pick> choices
) {
    public record Pick(@NotNull UUID choiceId, int quantity) {}
}
