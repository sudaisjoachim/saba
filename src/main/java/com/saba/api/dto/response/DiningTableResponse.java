package com.saba.api.dto.response;

import java.util.UUID;

public record DiningTableResponse(
        UUID id,
        UUID restaurantId,
        String tableNumber,
        int seats,
        boolean active,
        int qrTokenVersion,
        boolean qrCredentialConfigured
) {
}

