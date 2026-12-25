package com.saba.api.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record MenuItemAdminResponse(
        UUID id, UUID restaurantId, UUID categoryId, String sku, String name, String description,
        String imageUrl, BigDecimal price, BigDecimal taxRate, String taxCode, boolean available, int sortOrder,
        Instant createdAt, Instant updatedAt
) {
}

