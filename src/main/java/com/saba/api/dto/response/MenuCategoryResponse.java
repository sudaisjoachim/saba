package com.saba.api.dto.response;

import java.util.List;
import java.util.UUID;

public record MenuCategoryResponse(
        UUID id,
        String name,
        int sortOrder,
        List<MenuItemResponse> items
) {
}
