package com.digitalqueue.api.dto;

import java.time.Instant;
import java.util.UUID;

public record ClaimQrResponse(
        UUID claimId,
        String hmacTag,
        Instant expiresAt,
        String verificationCode,
        String counterLabel
) {}