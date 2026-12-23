package com.saba.api.dto.response;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record OrderItemResponse(
        Long id,
        UUID menuItemId,
        String itemName,
        int quantity,
        BigDecimal unitPrice,
        String taxCode,
        BigDecimal taxRate,
        List<SelectedModifierResponse> modifiers,
        String notes,
        String status,
        BigDecimal subtotal,
        BigDecimal taxAmount,
        BigDecimal total
) {
}
