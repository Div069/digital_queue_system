package com.digitalqueue.api.dto;

import java.util.List;
import java.util.UUID;

public record QuestionView(
        UUID id, String prompt, boolean multiple, boolean quantities, boolean required, List<ChoiceView> choices) {

    public record ChoiceView(UUID id, String name, Integer priceMinor, Integer minutes, boolean available) {}
}
