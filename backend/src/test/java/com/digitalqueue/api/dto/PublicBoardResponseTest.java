package com.digitalqueue.api.dto;

import static org.assertj.core.api.Assertions.assertThat;

import com.digitalqueue.domain.QueueStatus;
import com.digitalqueue.domain.TokenStatus;
import com.digitalqueue.domain.VisitTiming;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PublicBoardResponseTest {

    @Test
    void exposesOnlyWhatThePublicScreensShow() {
        var board = new QueueBoardResponse(
                UUID.randomUUID(), QueueStatus.OPEN, 7, null, List.of(),
                List.of(token("A-2", TokenStatus.WAITING, 300)),
                List.of(token("A-1", TokenStatus.CALLED, null)),
                List.of(token("A-0", TokenStatus.IN_SERVICE, 60)), VisitTiming.PREPARE_FIRST);

        JsonNode json = new ObjectMapper().valueToTree(PublicBoardResponse.from(board));

        for (String list : List.of("waiting", "called")) {
            assertThat(json.get(list).get(0).fieldNames())
                    .toIterable()
                    .containsExactlyInAnyOrder("displayNumber", "assignedCounterLabel", "waitRemainingSeconds");
        }
        assertThat(json.at("/waiting/0/displayNumber").asText()).isEqualTo("A-2");
        assertThat(json.at("/waiting/0/waitRemainingSeconds").asInt()).isEqualTo(300);
        assertThat(json.at("/called/0/assignedCounterLabel").asText()).isEqualTo("Counter 1");
        assertThat(json.toString()).doesNotContain("Asha Rao", "Document pickup", "Masala chai");
    }

    private static QueueBoardResponse.BoardToken token(String number, TokenStatus status, Integer wait) {
        return new QueueBoardResponse.BoardToken(
                UUID.randomUUID(), number, "Asha Rao", "Document pickup", status,
                null, null, false, 5, wait, "Counter 1",
                List.of(new ChosenItem("Masala chai", 2, 2000)));
    }
}
