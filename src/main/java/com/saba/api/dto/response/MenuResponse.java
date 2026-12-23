package com.saba.api.dto.response;

import java.util.List;
import java.util.UUID;

public record MenuResponse(
        UUID restaurantId,
        String currencyCode,
        List<MenuCategoryResponse> categories
) {
}
