CREATE TABLE order_submissions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    session_id UUID NOT NULL REFERENCES table_sessions (id) ON DELETE RESTRICT,
    round_number INT NOT NULL CHECK (round_number > 0),
    idempotency_key VARCHAR(128) NOT NULL CHECK (length(trim(idempotency_key)) > 0),
    request_hash CHAR(64) NOT NULL,
    source_client VARCHAR(20) NOT NULL
        CHECK (source_client IN ('KIOSK', 'WEB_QR', 'STAFF')),
    currency_code CHAR(3) NOT NULL,
    subtotal NUMERIC(14, 2) NOT NULL CHECK (subtotal >= 0),
    tax_amount NUMERIC(14, 2) NOT NULL CHECK (tax_amount >= 0),
    total NUMERIC(14, 2) NOT NULL CHECK (total >= 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_order_submissions_session_key UNIQUE (session_id, idempotency_key),
    CONSTRAINT uq_order_submissions_session_round UNIQUE (session_id, round_number)
);

CREATE INDEX idx_order_submissions_session_created
    ON order_submissions (session_id, created_at DESC);

ALTER TABLE order_items
    ADD COLUMN submission_id UUID REFERENCES order_submissions (id) ON DELETE RESTRICT,
    ADD COLUMN line_subtotal NUMERIC(14, 2),
    ADD COLUMN line_tax_amount NUMERIC(14, 2),
    ADD COLUMN line_total NUMERIC(14, 2);

ALTER TABLE order_items
    ADD CONSTRAINT ck_order_items_submission_amounts
    CHECK (
        (line_subtotal IS NULL AND line_tax_amount IS NULL AND line_total IS NULL)
        OR (
            line_subtotal IS NOT NULL AND line_tax_amount IS NOT NULL AND line_total IS NOT NULL
            AND line_subtotal >= 0 AND line_tax_amount >= 0 AND line_total >= 0
            AND line_total = line_subtotal + line_tax_amount
        )
    );

CREATE INDEX idx_order_items_submission
    ON order_items (submission_id, id)
    WHERE submission_id IS NOT NULL;

CREATE TRIGGER trg_audit_order_submissions
AFTER INSERT OR UPDATE OR DELETE ON order_submissions
FOR EACH ROW EXECUTE FUNCTION fn_audit_row_change();
