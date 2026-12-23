package com.saba.api.dto.request;

import jakarta.validation.constraints.Min;

public record OpenTableSessionRequest(
        @Min(value = 1, message = "must be at least 1")
        Integer guestCount
) {
}
