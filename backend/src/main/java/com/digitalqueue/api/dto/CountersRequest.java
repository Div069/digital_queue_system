package com.digitalqueue.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** The whole set of open counters, in order. Saved ones that are missing here get closed. */
public record CountersRequest(
        @NotEmpty(message = "Keep at least one counter.") @Size(max = 12) @Valid List<Counter> counters) {

    /** id is null for a new counter. No choices ticked for a question means it handles all of them. */
    public record Counter(
            UUID id,
            @NotBlank(message = "Every counter needs a name.") @Size(max = 64) String label,
            @NotNull Set<@NotNull UUID> choiceIds) {}
}
