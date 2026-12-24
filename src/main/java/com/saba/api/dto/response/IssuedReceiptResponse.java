package com.saba.api.dto.response;

import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.UUID;

public record IssuedReceiptResponse(
        UUID id,
        UUID sessionId,
        UUID paymentId,
        UUID restaurantId,
        String receiptNumber,
        JsonNode snapshot,
        Instant issuedAt
) {
}

