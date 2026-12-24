package com.saba.api.dto.response;

import java.time.Instant;
import java.util.UUID;

public record KitchenPosOutboxResponse(
        UUID id,
        UUID sessionId,
        UUID submissionId,
        String eventType,
        String status,
        int attemptCount,
        String providerReference,
        Instant nextAttemptAt,
        Instant acknowledgedAt
) {
}

