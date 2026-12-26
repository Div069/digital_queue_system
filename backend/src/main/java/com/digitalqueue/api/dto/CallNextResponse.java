package com.digitalqueue.api.dto;

import java.util.UUID;

public record CallNextResponse(UUID tokenId, String displayNumber, ClaimQrResponse claim) {}