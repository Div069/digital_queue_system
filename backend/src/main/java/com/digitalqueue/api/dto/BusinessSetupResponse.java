package com.digitalqueue.api.dto;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/** What owners edit. uncovered lists choices that no open counter handles. */
public record BusinessSetupResponse(
        List<QuestionView> questions, List<CounterView> counters, List<String> uncovered, List<StaffView> staff) {

    public record CounterView(UUID id, String label, Set<UUID> choiceIds) {}

    public record StaffView(UUID id, String username, boolean owner) {}
}
