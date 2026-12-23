package com.saba.api.audit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

class AuditContextSetterTest {

    @AfterEach
    void clearTransactionContext() {
        TransactionSynchronizationManager.clear();
    }

    @Test
    void rejectsCallsOutsideAnActiveTransaction() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        AuditContextSetter setter = new AuditContextSetter(jdbcTemplate);

        assertThrows(
                IllegalStateException.class,
                () -> setter.setActor("SYSTEM", null, null)
        );

        verifyNoInteractions(jdbcTemplate);
    }
}
