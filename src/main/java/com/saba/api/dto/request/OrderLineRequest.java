package com.saba.api.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public record OrderLineRequest(
        @NotNull UUID menuItemId,
        @Min(1) @Max(100) int quantity,
        @Size(max = 1000) String notes,
        @Size(max = 50) List<@NotNull @Valid ModifierSelectionRequest> modifiers
) {
}
