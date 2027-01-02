package com.digitalqueue.api.dto;

import com.digitalqueue.domain.BusinessType;
import java.util.List;
import java.util.UUID;

/** A business's own page: everything a customer needs to join. */
public record PublicBusinessResponse(
        String slug,
        String name,
        BusinessType type,
        boolean live,
        boolean accepting,
        UUID queueId,
        long waiting,
        List<QuestionView> questions
) {}
