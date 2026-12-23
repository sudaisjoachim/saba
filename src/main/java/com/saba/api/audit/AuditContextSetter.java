package com.saba.api.audit;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Objects;

@Component
public class AuditContextSetter {

    private static final String SET_AUDIT_CONTEXT_SQL = """
            SELECT set_config('app.actor_type', ?, TRUE),
                   set_config('app.actor_id', ?, TRUE),
                   set_config('app.request_id', ?, TRUE)
            """;

    private final JdbcTemplate jdbcTemplate;

    public AuditContextSetter(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void setActor(String actorType, String actorId, String requestId) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("Audit context must be set inside an active transaction");
        }

        jdbcTemplate.query(
                SET_AUDIT_CONTEXT_SQL,
                resultSet -> null,
                Objects.requireNonNull(actorType, "actorType"),
                actorId == null ? "" : actorId,
                requestId == null ? "" : requestId
        );
    }
}
