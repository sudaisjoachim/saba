package com.saba.api.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public record KitchenPosAcknowledgementRequest(
        @NotNull UUID outboxId,
        @NotBlank @Size(max = 255) String providerReference,
        @NotNull Instant acknowledgedAt,
        String status
) {
}

