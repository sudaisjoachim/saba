package com.saba.api.dto.response;

import java.time.Instant;
import java.util.UUID;

/** Returned only once by the authenticated QR rotation operation. */
public record TableQrCredentialResponse(
        UUID restaurantId,
        UUID tableId,
        int tokenVersion,
        String tableToken,
        Instant issuedAt
) {
}

