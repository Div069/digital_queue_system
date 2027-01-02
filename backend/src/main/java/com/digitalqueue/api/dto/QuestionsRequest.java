package com.digitalqueue.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/** The whole set of questions. Saved ones that are missing here get removed. */
public record QuestionsRequest(@NotNull @Size(max = 5) @Valid List<Question> questions) {

    /** id is null for a new question. */
    public record Question(
            UUID id,
            @NotBlank(message = "Every question needs its wording.") @Size(max = 120) String prompt,
            boolean multiple,
            boolean quantities,
            boolean required,
            @NotEmpty(message = "Every question needs at least one choice.") @Size(max = 100) @Valid
            List<Choice> choices) {}

    /** id is null for a new choice. */
    public record Choice(
            UUID id,
            @NotBlank(message = "Every choice needs a name.") @Size(max = 80) String name,
            @Min(0) @Max(10_000_000) Integer priceMinor,
            @Min(1) @Max(240) Integer minutes,
            boolean available) {}
}
