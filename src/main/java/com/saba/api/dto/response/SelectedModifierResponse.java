package com.saba.api.dto.response;

import java.math.BigDecimal;
import java.util.UUID;

public record SelectedModifierResponse(
        UUID groupId,
        String groupName,
        String optionCode,
        String label,
        BigDecimal priceDelta
) {
}
