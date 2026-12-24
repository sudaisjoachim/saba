package com.saba.api.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpsertDiningTableRequest(
        @NotBlank @Size(max = 20) String tableNumber,
        @Min(1) @Max(100) int seats,
        boolean active
) {
}

