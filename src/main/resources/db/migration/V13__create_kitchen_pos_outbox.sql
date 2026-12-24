CREATE TABLE kitchen_pos_outbox (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    restaurant_id UUID NOT NULL REFERENCES restaurants (id) ON DELETE RESTRICT,
    session_id UUID NOT NULL REFERENCES table_sessions (id) ON DELETE RESTRICT,
    submission_id UUID NOT NULL UNIQUE REFERENCES order_submissions (id) ON DELETE RESTRICT,
    event_type VARCHAR(40) NOT NULL CHECK (event_type IN ('ORDER_SUBMITTED')),
    idempotency_key VARCHAR(128) NOT NULL UNIQUE,
    provider_code VARCHAR(30),
    payload JSONB NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING'
        CHECK (status IN ('PENDING', 'PROCESSING', 'ACKNOWLEDGED', 'RETRYING', 'FAILED')),
    attempt_count INT NOT NULL DEFAULT 0 CHECK (attempt_count >= 0),
    provider_ref TEXT,
    last_error TEXT,
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    claimed_until TIMESTAMPTZ,
    acknowledged_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_kitchen_pos_outbox_submission UNIQUE (submission_id)
);

CREATE INDEX idx_kitchen_pos_outbox_due
    ON kitchen_pos_outbox (status, next_attempt_at)
    WHERE status IN ('PENDING', 'RETRYING');

CREATE INDEX idx_kitchen_pos_outbox_session_submission
    ON kitchen_pos_outbox (session_id, submission_id);

CREATE TRIGGER trg_audit_kitchen_pos_outbox
AFTER INSERT OR UPDATE OR DELETE ON kitchen_pos_outbox
FOR EACH ROW EXECUTE FUNCTION fn_audit_row_change();

