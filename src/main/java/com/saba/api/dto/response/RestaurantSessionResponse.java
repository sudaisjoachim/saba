package com.saba.api.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record RestaurantSessionResponse(
        UUID id,
        UUID tableId,
        String status,
        Integer guestCount,
        BigDecimal taxRate,
        Instant openedAt,
        BigDecimal orderTotal,
        BigDecimal paidAmount,
        BigDecimal remainingBalance
) {
}

