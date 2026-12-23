CREATE TABLE restaurant_receipt_settings (
    restaurant_id UUID PRIMARY KEY REFERENCES restaurants (id) ON DELETE CASCADE,
    legal_name VARCHAR(255) NOT NULL CHECK (length(trim(legal_name)) > 0),
    display_name VARCHAR(255),
    logo_url TEXT,
    tax_identifier_label VARCHAR(64),
    tax_identifier VARCHAR(100),
    address_text TEXT,
    phone VARCHAR(50),
    email VARCHAR(254),
    website VARCHAR(2048),
    header_text VARCHAR(1000),
    footer_text VARCHAR(1000),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT ck_receipt_tax_identifier_pair CHECK (
        (tax_identifier_label IS NULL AND tax_identifier IS NULL)
        OR (
            tax_identifier_label IS NOT NULL AND length(trim(tax_identifier_label)) > 0
            AND tax_identifier IS NOT NULL AND length(trim(tax_identifier)) > 0
        )
    )
);

CREATE TRIGGER trg_audit_restaurant_receipt_settings
AFTER INSERT OR UPDATE OR DELETE ON restaurant_receipt_settings
FOR EACH ROW EXECUTE FUNCTION fn_audit_row_change();

