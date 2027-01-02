package com.digitalqueue.api.dto;

import com.digitalqueue.domain.TokenStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record TokenViewResponse(
        UUID tokenId,
        UUID queueId,
        String displayNumber,
        String serviceNote,
        TokenStatus status,
        Long peopleAhead,
        UUID counterId,
        String assignedCounterLabel,
        Instant calledAt,
        ClaimQrResponse activeClaim,
        Integer waitRemainingSeconds,
        String customerHint,
        String businessSlug,
        String businessName,
        List<ChosenItem> choices
) {}