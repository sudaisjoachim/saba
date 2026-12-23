package com.saba.api.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateReceiptSettingsRequest(
        @NotBlank @Size(max = 255) String legalName,
        @Size(max = 255) String displayName,
        @Size(max = 2048) String logoUrl,
        @Size(max = 64) String taxIdentifierLabel,
        @Size(max = 100) String taxIdentifier,
        @Size(max = 5000) String addressText,
        @Size(max = 50) String phone,
        @Email @Size(max = 254) String email,
        @Size(max = 2048) String website,
        @Size(max = 1000) String headerText,
        @Size(max = 1000) String footerText
) {
}
