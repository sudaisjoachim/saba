package com.saba.api.domain;

import com.saba.api.domain.enums.FiscalStatus;
import com.saba.api.domain.enums.OrderItemStatus;
import com.saba.api.domain.enums.PaymentStatus;
import com.saba.api.domain.enums.SessionStatus;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DomainStatusTest {

    @Test
    void statusesMatchTheDatabaseChecks() {
        assertArrayEquals(
                new String[]{"OPEN", "BILLED", "REQUESTED", "PAID", "CLOSED"},
                names(SessionStatus.values())
        );
        assertArrayEquals(
                new String[]{"PENDING", "SUBMITTED", "KITCHEN", "SERVED", "CANCELLED"},
                names(OrderItemStatus.values())
        );
        assertArrayEquals(
                new String[]{"PENDING", "PROCESSING", "COMPLETED", "FAILED", "REFUNDED"},
                names(PaymentStatus.values())
        );
        assertArrayEquals(
                new String[]{"PENDING", "PROCESSING", "SUBMITTED", "FAILED", "RETRYING"},
                names(FiscalStatus.values())
        );
    }

    @Test
    void orderItemTransitionsFollowThePersistedLifecycle() {
        assertTrue(OrderItemStatus.PENDING.canTransitionTo(OrderItemStatus.SUBMITTED));
        assertTrue(OrderItemStatus.SUBMITTED.canTransitionTo(OrderItemStatus.KITCHEN));
        assertTrue(OrderItemStatus.KITCHEN.canTransitionTo(OrderItemStatus.SERVED));
        assertTrue(OrderItemStatus.KITCHEN.canTransitionTo(OrderItemStatus.CANCELLED));
        assertFalse(OrderItemStatus.SERVED.canTransitionTo(OrderItemStatus.CANCELLED));
        assertFalse(OrderItemStatus.CANCELLED.canTransitionTo(OrderItemStatus.PENDING));
        assertFalse(OrderItemStatus.PENDING.canTransitionTo(null));
    }

    private String[] names(Enum<?>[] values) {
        return java.util.Arrays.stream(values)
                .map(Enum::name)
                .toArray(String[]::new);
    }
}
