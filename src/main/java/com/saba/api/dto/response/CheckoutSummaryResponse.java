package com.saba.api.dto.response;

import java.math.BigDecimal;
import java.util.UUID;

public record CheckoutSummaryResponse(
        UUID sessionId,
        String currencyCode,
        String status,
        BigDecimal orderTotal,
        BigDecimal paidAmount,
        BigDecimal remainingBalance,
        boolean paymentAvailable
) {
}

