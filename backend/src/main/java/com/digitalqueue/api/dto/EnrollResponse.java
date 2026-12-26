package com.digitalqueue.api.dto;

import com.digitalqueue.domain.TokenStatus;
import java.util.UUID;

public record EnrollResponse(
        UUID tokenId,
        String displayNumber,
        String accessSecret,
        long peopleAhead,
        TokenStatus status
) {}