ALTER TABLE dining_tables
    ADD COLUMN qr_token_hash BYTEA,
    ADD CONSTRAINT ck_dining_tables_qr_token_hash_length
        CHECK (qr_token_hash IS NULL OR octet_length(qr_token_hash) = 32);

CREATE UNIQUE INDEX uq_dining_tables_qr_token_hash
    ON dining_tables (qr_token_hash)
    WHERE qr_token_hash IS NOT NULL;

