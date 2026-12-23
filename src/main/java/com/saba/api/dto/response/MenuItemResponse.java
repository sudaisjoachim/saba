package com.saba.api.dto.response;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record MenuItemResponse(
        UUID id,
        String sku,
        String name,
        String description,
        String imageUrl,
        BigDecimal price,
        String taxCode,
        BigDecimal taxRate,
        List<ModifierGroupResponse> modifierGroups
) {
}
