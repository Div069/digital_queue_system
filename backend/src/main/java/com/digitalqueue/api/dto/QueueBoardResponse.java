package com.digitalqueue.api.dto;

import com.digitalqueue.domain.QueueStatus;
import com.digitalqueue.domain.TokenStatus;
import com.digitalqueue.domain.VisitTiming;
import java.util.List;
import java.util.UUID;

public record QueueBoardResponse(
        UUID queueId,
        QueueStatus queueStatus,
        long queueVersion,
        Integer defaultWaitMinutes,
        List<CounterOption> counters,
        List<BoardToken> waiting,
        List<BoardToken> called,
        List<BoardToken> inService,
        VisitTiming timing
) {
    public record CounterOption(UUID counterId, String label) {}

    public record BoardToken(
            UUID tokenId,
            String displayNumber,
            String displayName,
            String serviceNote,
            TokenStatus status,
            UUID counterId,
            UUID assignedCounterId,
            boolean verified,
            Integer orderMinutes,
            Integer waitRemainingSeconds,
            String assignedCounterLabel,
            List<ChosenItem> choices
    ) {}
}