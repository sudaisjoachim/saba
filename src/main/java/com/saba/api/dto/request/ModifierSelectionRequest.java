package com.saba.api.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record ModifierSelectionRequest(
        @NotNull UUID groupId,
        @NotBlank @Size(max = 40) String optionCode
) {
}
