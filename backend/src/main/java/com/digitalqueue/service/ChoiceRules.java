package com.digitalqueue.service;

import com.digitalqueue.api.dto.EnrollRequest.Pick;
import com.digitalqueue.domain.VisitTiming;
import com.digitalqueue.exception.ApiException;
import com.digitalqueue.persistence.entity.ChoiceEntity;
import com.digitalqueue.persistence.entity.QuestionEntity;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;

/** What customers may pick, which counters can handle it, and how long it takes. */
public final class ChoiceRules {

    static final int MAX_QUANTITY = 20;

    private ChoiceRules() {}

    public record Line(ChoiceEntity choice, int quantity) {}

    /** Checks picks against the business's own questions, so nothing the browser sends is trusted. */
    public static List<Line> resolve(List<QuestionEntity> questions, List<ChoiceEntity> choices, List<Pick> picks) {
        Map<UUID, Integer> wanted = new HashMap<>();
        for (Pick pick : picks) {
            if (wanted.put(pick.choiceId(), pick.quantity()) != null) {
                throw invalid("The same item was sent twice.");
            }
        }
        List<Line> lines = new ArrayList<>();
        for (QuestionEntity question : questions) {
            int picked = 0;
            for (ChoiceEntity choice : choices) {
                Integer quantity = choice.getQuestionId().equals(question.getId()) ? wanted.remove(choice.getId()) : null;
                if (quantity == null) {
                    continue;
                }
                if (!choice.isAvailable()) {
                    throw invalid(choice.getName() + " isn't available right now.");
                }
                if (quantity < 1 || quantity > (question.isQuantities() ? MAX_QUANTITY : 1)) {
                    throw invalid("That quantity of " + choice.getName() + " isn't allowed.");
                }
                lines.add(new Line(choice, quantity));
                picked++;
            }
            if (picked == 0 && question.isRequired()) {
                throw invalid("Choose an answer for: " + question.getPrompt());
            }
            if (picked > 1 && !question.isMultiple()) {
                throw invalid("Choose only one answer for: " + question.getPrompt());
            }
        }
        if (!wanted.isEmpty()) {
            throw invalid("The choices here have changed. Reload the page and choose again.");
        }
        return lines;
    }

    /** A counter with nothing ticked for a question handles every answer to it. */
    public static boolean handles(Set<UUID> ticked, ChoiceEntity choice, List<ChoiceEntity> choices) {
        return ticked.contains(choice.getId())
                || choices.stream()
                        .filter(c -> c.getQuestionId().equals(choice.getQuestionId()))
                        .noneMatch(c -> ticked.contains(c.getId()));
    }

    /**
     * Items in an order are made side by side, so the longest one sets the time. Services happen one
     * after another, so they add up. Null when nothing picked has a time; staff then set it.
     */
    public static Integer estimateSeconds(VisitTiming timing, List<Line> lines) {
        List<Line> timed = lines.stream().filter(l -> l.choice().getMinutes() != null).toList();
        if (timing == VisitTiming.CALL_ONLY || timed.isEmpty()) {
            return null;
        }
        return 60 * (timing == VisitTiming.PREPARE_FIRST
                ? timed.stream().mapToInt(l -> l.choice().getMinutes()).max().getAsInt()
                : timed.stream().mapToInt(l -> l.choice().getMinutes() * l.quantity()).sum());
    }

    /** Names of choices that none of these counters handle. */
    public static List<String> uncovered(List<ChoiceEntity> choices, List<Set<UUID>> tickedByCounter) {
        return choices.stream()
                .filter(choice -> tickedByCounter.stream().noneMatch(ticked -> handles(ticked, choice, choices)))
                .map(ChoiceEntity::getName)
                .toList();
    }

    private static ApiException invalid(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "CHOICE_INVALID", message);
    }
}
