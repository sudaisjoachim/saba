CREATE TABLE table_sessions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    restaurant_id UUID NOT NULL REFERENCES restaurants (id) ON DELETE RESTRICT,
    table_id UUID NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'OPEN'
        CHECK (status IN ('OPEN', 'BILLED', 'REQUESTED', 'PAID', 'CLOSED')),
    guest_count INT CHECK (guest_count IS NULL OR guest_count > 0),
    tax_rate NUMERIC(5, 4) NOT NULL CHECK (tax_rate >= 0 AND tax_rate <= 1),
    opened_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    closed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_table_sessions_table_restaurant
        FOREIGN KEY (table_id, restaurant_id)
        REFERENCES dining_tables (id, restaurant_id)
        ON DELETE RESTRICT
);

CREATE UNIQUE INDEX uq_active_session_per_table
    ON table_sessions (table_id)
    WHERE status IN ('OPEN', 'BILLED', 'REQUESTED');

CREATE INDEX idx_table_sessions_restaurant_status
    ON table_sessions (restaurant_id, status);

CREATE TABLE order_items (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    session_id UUID NOT NULL REFERENCES table_sessions (id) ON DELETE RESTRICT,
    menu_item_id UUID NOT NULL REFERENCES menu_items (id) ON DELETE RESTRICT,
    round_number INT NOT NULL DEFAULT 1 CHECK (round_number > 0),
    source_client VARCHAR(20) NOT NULL
        CHECK (source_client IN ('KIOSK', 'WEB_QR', 'STAFF')),
    item_name TEXT NOT NULL,
    quantity INT NOT NULL CHECK (quantity > 0),
    unit_price NUMERIC(10, 2) NOT NULL CHECK (unit_price >= 0),
    tax_rate NUMERIC(5, 4) NOT NULL CHECK (tax_rate >= 0 AND tax_rate <= 1),
    modifiers_json JSONB NOT NULL DEFAULT '[]'::jsonb,
    notes TEXT,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING'
        CHECK (status IN ('PENDING', 'SUBMITTED', 'KITCHEN', 'SERVED', 'CANCELLED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_order_items_session_round
    ON order_items (session_id, round_number);

CREATE INDEX idx_order_items_status ON order_items (status)
    WHERE status IN ('PENDING', 'SUBMITTED', 'KITCHEN');
