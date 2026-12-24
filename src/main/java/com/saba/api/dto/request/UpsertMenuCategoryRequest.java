package com.saba.api.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpsertMenuCategoryRequest(
        @NotBlank @Size(max = 200) String name,
        @Min(0) int sortOrder,
        boolean active
) {
}

