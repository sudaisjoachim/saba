CREATE EXTENSION IF NOT EXISTS pgcrypto;

CREATE TABLE restaurants (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name TEXT NOT NULL,
    currency_code CHAR(3) NOT NULL DEFAULT 'JPY',
    default_tax_rate NUMERIC(5, 4) NOT NULL
        CHECK (default_tax_rate >= 0 AND default_tax_rate <= 1),
    timezone VARCHAR(50) NOT NULL DEFAULT 'Asia/Tokyo',
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE dining_tables (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    restaurant_id UUID NOT NULL REFERENCES restaurants (id) ON DELETE RESTRICT,
    table_number VARCHAR(20) NOT NULL,
    seats INT NOT NULL DEFAULT 4 CHECK (seats > 0),
    qr_token_version INT NOT NULL DEFAULT 1,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_dining_tables_restaurant_number
        UNIQUE (restaurant_id, table_number),
    CONSTRAINT uq_dining_tables_id_restaurant
        UNIQUE (id, restaurant_id)
);

CREATE INDEX idx_dining_tables_restaurant
    ON dining_tables (restaurant_id)
    WHERE is_active = TRUE;
