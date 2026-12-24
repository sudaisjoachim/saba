package com.saba.api.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

public record UpsertMenuItemRequest(
        @NotNull UUID categoryId,
        @Size(max = 40) String sku,
        @NotBlank @Size(max = 200) String name,
        String description,
        String imageUrl,
        @NotNull @DecimalMin("0") BigDecimal price,
        BigDecimal taxRate,
        @Size(max = 10) String taxCode,
        boolean available,
        @Min(0) int sortOrder
) {
}

