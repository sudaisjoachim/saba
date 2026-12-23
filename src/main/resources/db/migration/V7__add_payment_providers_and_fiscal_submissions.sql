ALTER TABLE restaurants
    ADD COLUMN country_code VARCHAR(2) NOT NULL DEFAULT 'JP'
        CHECK (country_code ~ '^[A-Z]{2}$'),
    ADD COLUMN fiscal_provider_code VARCHAR(30) NOT NULL DEFAULT 'NONE';

CREATE TABLE restaurant_payment_providers (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    restaurant_id UUID NOT NULL REFERENCES restaurants (id) ON DELETE RESTRICT,
    provider_code VARCHAR(30) NOT NULL
        CHECK (length(trim(provider_code)) BETWEEN 1 AND 30),
    is_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_restaurant_payment_provider
        UNIQUE (restaurant_id, provider_code)
);

CREATE INDEX idx_restaurant_payment_providers_enabled
    ON restaurant_payment_providers (restaurant_id, provider_code)
    WHERE is_enabled = TRUE;

ALTER TABLE menu_items
    ADD COLUMN tax_code VARCHAR(10);

ALTER TABLE order_items
    ADD COLUMN tax_code VARCHAR(10);

ALTER TABLE payments
    ADD COLUMN restaurant_id UUID,
    ADD COLUMN provider_code VARCHAR(30);

UPDATE payments AS p
SET restaurant_id = s.restaurant_id
FROM table_sessions AS s
WHERE s.id = p.session_id;

ALTER TABLE table_sessions
    ADD CONSTRAINT uq_table_sessions_id_restaurant
        UNIQUE (id, restaurant_id);

ALTER TABLE payments
    ALTER COLUMN restaurant_id SET NOT NULL,
    ADD CONSTRAINT fk_payments_session_restaurant
        FOREIGN KEY (session_id, restaurant_id)
        REFERENCES table_sessions (id, restaurant_id)
        ON DELETE RESTRICT,
    ADD CONSTRAINT fk_payments_restaurant_provider
        FOREIGN KEY (restaurant_id, provider_code)
        REFERENCES restaurant_payment_providers (restaurant_id, provider_code)
        ON DELETE RESTRICT,
    ADD CONSTRAINT uq_payments_id_session
        UNIQUE (id, session_id);

ALTER TABLE payments
    DROP CONSTRAINT payments_method_check,
    ADD CONSTRAINT ck_payments_method
        CHECK (method IN ('CASH', 'CARD', 'QR_PAY', 'IC_CARD', 'MOBILE_MONEY', 'OTHER')),
    DROP CONSTRAINT payments_status_check,
    ADD CONSTRAINT ck_payments_status
        CHECK (status IN ('PENDING', 'PROCESSING', 'COMPLETED', 'FAILED', 'REFUNDED')),
    ADD CONSTRAINT ck_mobile_money_requires_provider
        CHECK (method <> 'MOBILE_MONEY' OR provider_code IS NOT NULL);

CREATE TABLE fiscal_submissions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    session_id UUID NOT NULL REFERENCES table_sessions (id) ON DELETE RESTRICT,
    payment_id UUID,
    provider_code VARCHAR(30) NOT NULL
        CHECK (length(trim(provider_code)) BETWEEN 1 AND 30),
    idempotency_key VARCHAR(64) NOT NULL UNIQUE,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING'
        CHECK (status IN ('PENDING', 'PROCESSING', 'SUBMITTED', 'FAILED', 'RETRYING')),
    external_receipt_no TEXT,
    sdc_id TEXT,
    signature TEXT,
    qr_payload TEXT,
    request_payload JSONB NOT NULL,
    response_payload JSONB,
    retry_count INT NOT NULL DEFAULT 0 CHECK (retry_count >= 0),
    last_error TEXT,
    last_attempt_at TIMESTAMPTZ,
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    claimed_until TIMESTAMPTZ,
    submitted_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_fiscal_submission_payment_session
        FOREIGN KEY (payment_id, session_id)
        REFERENCES payments (id, session_id)
        ON DELETE RESTRICT
);

CREATE INDEX idx_fiscal_submissions_pending
    ON fiscal_submissions (next_attempt_at, created_at)
    WHERE status IN ('PENDING', 'RETRYING');

CREATE UNIQUE INDEX uq_fiscal_external_receipt
    ON fiscal_submissions (provider_code, sdc_id, external_receipt_no)
    WHERE external_receipt_no IS NOT NULL;
