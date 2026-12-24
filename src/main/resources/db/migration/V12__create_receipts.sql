CREATE TABLE issued_receipts (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    session_id UUID NOT NULL REFERENCES table_sessions (id) ON DELETE RESTRICT,
    payment_id UUID NOT NULL,
    restaurant_id UUID NOT NULL,
    receipt_number VARCHAR(64) NOT NULL UNIQUE,
    snapshot JSONB NOT NULL,
    issued_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_issued_receipts_session UNIQUE (session_id),
    CONSTRAINT fk_issued_receipts_payment_session
        FOREIGN KEY (payment_id, session_id)
        REFERENCES payments (id, session_id)
        ON DELETE RESTRICT,
    CONSTRAINT fk_issued_receipts_restaurant_session
        FOREIGN KEY (session_id, restaurant_id)
        REFERENCES table_sessions (id, restaurant_id)
        ON DELETE RESTRICT
);

CREATE INDEX idx_issued_receipts_session ON issued_receipts (session_id);

CREATE TRIGGER trg_audit_issued_receipts
AFTER INSERT OR UPDATE OR DELETE ON issued_receipts
FOR EACH ROW EXECUTE FUNCTION fn_audit_row_change();

