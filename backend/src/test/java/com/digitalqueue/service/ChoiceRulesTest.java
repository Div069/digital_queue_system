package com.digitalqueue.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.digitalqueue.api.dto.EnrollRequest.Pick;
import com.digitalqueue.domain.VisitTiming;
import com.digitalqueue.exception.ApiException;
import com.digitalqueue.persistence.entity.ChoiceEntity;
import com.digitalqueue.persistence.entity.QuestionEntity;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ChoiceRulesTest {

    private final QuestionEntity menu = question("What would you like?", true, true, true);
    private final QuestionEntity payment = question("How are you paying?", false, false, false);
    private final ChoiceEntity coffee = choice(menu, "Coffee", 4);
    private final ChoiceEntity sandwich = choice(menu, "Sandwich", 8);
    private final ChoiceEntity cash = choice(payment, "Cash", null);
    private final ChoiceEntity card = choice(payment, "Card", null);
    private final List<QuestionEntity> questions = List.of(menu, payment);
    private final List<ChoiceEntity> choices = List.of(coffee, sandwich, cash, card);

    @Test
    void acceptsAValidOrder() {
        var lines = resolve(new Pick(cash.getId(), 1), new Pick(coffee.getId(), 3));

        assertThat(lines).extracting(l -> l.choice().getName() + " x" + l.quantity())
                .containsExactly("Coffee x3", "Cash x1");
    }

    @Test
    void rejectsPicksTheBusinessDoesNotAllow() {
        assertRejected("Choose an answer");
        assertRejected("have changed", new Pick(coffee.getId(), 1), new Pick(UUID.randomUUID(), 1));
        assertRejected("quantity", new Pick(coffee.getId(), 0));
        assertRejected("quantity", new Pick(coffee.getId(), 21));
        assertRejected("quantity", new Pick(coffee.getId(), 1), new Pick(cash.getId(), 2));
        assertRejected("twice", new Pick(coffee.getId(), 1), new Pick(coffee.getId(), 1));
        assertRejected("only one", new Pick(coffee.getId(), 1), new Pick(cash.getId(), 1), new Pick(card.getId(), 1));
        coffee.setAvailable(false);
        assertRejected("isn't available", new Pick(coffee.getId(), 1));
    }

    @Test
    void aCounterIsOnlyLimitedOnQuestionsItHasTicksFor() {
        Set<UUID> cashOnly = Set.of(cash.getId());

        assertThat(ChoiceRules.handles(cashOnly, cash, choices)).isTrue();
        assertThat(ChoiceRules.handles(cashOnly, card, choices)).isFalse();
        assertThat(ChoiceRules.handles(cashOnly, coffee, choices)).isTrue();
        assertThat(ChoiceRules.handles(Set.of(), card, choices)).isTrue();
        assertThat(ChoiceRules.uncovered(choices, List.of(cashOnly))).containsExactly("Card");
        assertThat(ChoiceRules.uncovered(choices, List.of(cashOnly, Set.of()))).isEmpty();
    }

    @Test
    void ordersTakeTheirLongestItemAndServicesAddUp() {
        var lines = resolve(new Pick(coffee.getId(), 2), new Pick(sandwich.getId(), 1), new Pick(cash.getId(), 1));

        assertThat(ChoiceRules.estimateSeconds(VisitTiming.PREPARE_FIRST, lines)).isEqualTo(8 * 60);
        assertThat(ChoiceRules.estimateSeconds(VisitTiming.TIMED_SERVICE, lines)).isEqualTo(16 * 60);
        assertThat(ChoiceRules.estimateSeconds(VisitTiming.CALL_ONLY, lines)).isNull();
    }

    private List<ChoiceRules.Line> resolve(Pick... picks) {
        return ChoiceRules.resolve(questions, choices, List.of(picks));
    }

    private void assertRejected(String message, Pick... picks) {
        assertThatThrownBy(() -> resolve(picks)).isInstanceOf(ApiException.class).hasMessageContaining(message);
    }

    private static QuestionEntity question(String prompt, boolean multiple, boolean quantities, boolean required) {
        QuestionEntity q = new QuestionEntity();
        q.setId(UUID.randomUUID());
        q.setPrompt(prompt);
        q.setMultiple(multiple);
        q.setQuantities(quantities);
        q.setRequired(required);
        return q;
    }

    private static ChoiceEntity choice(QuestionEntity question, String name, Integer minutes) {
        ChoiceEntity c = new ChoiceEntity();
        c.setId(UUID.randomUUID());
        c.setQuestionId(question.getId());
        c.setName(name);
        c.setMinutes(minutes);
        c.setAvailable(true);
        return c;
    }
}
