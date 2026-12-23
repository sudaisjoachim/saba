package com.saba.api.dto.response;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record OrderSubmissionResponse(
        UUID id,
        UUID sessionId,
        int roundNumber,
        String sourceClient,
        String status,
        String currencyCode,
        BigDecimal subtotal,
        BigDecimal taxAmount,
        BigDecimal total,
        List<TaxBreakdownResponse> taxBreakdown,
        List<OrderItemResponse> items
) {
}
