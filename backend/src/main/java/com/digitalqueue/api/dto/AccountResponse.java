package com.digitalqueue.api.dto;

import com.digitalqueue.domain.BusinessType;
import com.digitalqueue.domain.VisitTiming;
import java.util.UUID;

public record AccountResponse(
        String username,
        boolean owner,
        String slug,
        String businessName,
        BusinessType type,
        VisitTiming timing,
        boolean live,
        boolean accepting,
        UUID queueId
) {}
