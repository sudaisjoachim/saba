package com.saba.api.dto.response;

import java.time.Instant;
import java.util.UUID;

public record ReceiptSettingsResponse(
        UUID restaurantId,
        String legalName,
        String displayName,
        String logoUrl,
        String taxIdentifierLabel,
        String taxIdentifier,
        String addressText,
        String phone,
        String email,
        String website,
        String headerText,
        String footerText,
        Instant createdAt,
        Instant updatedAt
) {
}

