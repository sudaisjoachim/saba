package com.saba.api.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record TableSessionResponse(
        UUID id,
        UUID restaurantId,
        UUID tableId,
        String status,
        Integer guestCount,
        BigDecimal taxRate,
        Instant openedAt
) {
}
