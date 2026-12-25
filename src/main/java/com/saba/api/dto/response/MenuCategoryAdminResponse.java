package com.saba.api.dto.response;

import java.time.Instant;
import java.util.UUID;

public record MenuCategoryAdminResponse(
        UUID id, UUID restaurantId, String name, int sortOrder, boolean active, Instant createdAt, Instant updatedAt
) {
}

