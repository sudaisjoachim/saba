package com.saba.api.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PaymentResponse(
        UUID id,
        UUID sessionId,
        String method,
        String status,
        BigDecimal amount,
        BigDecimal remainingBalance,
        String externalRef,
        String providerCode,
        Instant paidAt
) {
}

