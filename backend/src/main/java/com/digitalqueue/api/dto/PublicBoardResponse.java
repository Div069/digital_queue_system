package com.digitalqueue.api.dto;

import com.digitalqueue.domain.QueueStatus;
import java.util.List;
import java.util.UUID;

/**
 * The board anyone can read without signing in (TV, home page, live stream).
 * Lists only what those screens show. Never add customer names, orders, service notes or token ids here.
 */
public record PublicBoardResponse(
        UUID queueId,
        QueueStatus queueStatus,
        long queueVersion,
        List<PublicToken> waiting,
        List<PublicToken> called
) {
    public record PublicToken(
            String displayNumber,
            String assignedCounterLabel,
            Integer waitRemainingSeconds
    ) {}

    public static PublicBoardResponse from(QueueBoardResponse board) {
        return new PublicBoardResponse(
                board.queueId(),
                board.queueStatus(),
                board.queueVersion(),
                publicTokens(board.waiting()),
                publicTokens(board.called()));
    }

    private static List<PublicToken> publicTokens(List<QueueBoardResponse.BoardToken> tokens) {
        return tokens.stream()
                .map(t -> new PublicToken(t.displayNumber(), t.assignedCounterLabel(), t.waitRemainingSeconds()))
                .toList();
    }
}
