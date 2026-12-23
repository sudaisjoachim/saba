package com.saba.api.domain.enums;

public enum OrderItemStatus {
    PENDING,
    SUBMITTED,
    KITCHEN,
    SERVED,
    CANCELLED;

    public boolean canTransitionTo(OrderItemStatus nextStatus) {
        if (nextStatus == null) {
            return false;
        }

        return switch (this) {
            case PENDING -> nextStatus == SUBMITTED || nextStatus == CANCELLED;
            case SUBMITTED -> nextStatus == KITCHEN || nextStatus == CANCELLED;
            case KITCHEN -> nextStatus == SERVED || nextStatus == CANCELLED;
            case SERVED, CANCELLED -> false;
        };
    }
}
