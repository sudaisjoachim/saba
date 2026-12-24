package com.saba.api.dto.request;

import com.saba.api.domain.enums.OrderItemStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateOrderItemStatusRequest(
        @NotNull OrderItemStatus status
) {
}

