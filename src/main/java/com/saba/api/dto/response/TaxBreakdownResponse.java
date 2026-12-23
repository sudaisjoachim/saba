package com.saba.api.dto.response;

import java.math.BigDecimal;

public record TaxBreakdownResponse(
        String taxCode,
        BigDecimal taxableAmount,
        BigDecimal taxAmount
) {
}

