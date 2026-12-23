CREATE TABLE audit_logs (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    table_name TEXT NOT NULL,
    row_pk TEXT NOT NULL,
    action VARCHAR(10) NOT NULL CHECK (action IN ('INSERT', 'UPDATE', 'DELETE')),
    old_data JSONB,
    new_data JSONB,
    changed_cols TEXT[],
    actor_type VARCHAR(20),
    actor_id TEXT,
    request_id TEXT,
    changed_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_audit_logs_table_pk
    ON audit_logs (table_name, row_pk, changed_at DESC);

CREATE INDEX idx_audit_logs_changed_at ON audit_logs (changed_at DESC);

CREATE INDEX idx_audit_logs_actor ON audit_logs (actor_type, actor_id)
    WHERE actor_id IS NOT NULL;

CREATE OR REPLACE FUNCTION fn_audit_row_change()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    v_pk TEXT;
    v_old_json JSONB;
    v_new_json JSONB;
    v_actor_type TEXT := NULLIF(current_setting('app.actor_type', TRUE), '');
    v_actor_id TEXT := NULLIF(current_setting('app.actor_id', TRUE), '');
    v_request_id TEXT := NULLIF(current_setting('app.request_id', TRUE), '');
    v_changed TEXT[] := ARRAY[]::TEXT[];
BEGIN
    IF TG_OP = 'INSERT' THEN
        v_new_json := to_jsonb(NEW);
        v_pk := COALESCE(v_new_json->>'id', '');
    ELSIF TG_OP = 'UPDATE' THEN
        v_old_json := to_jsonb(OLD);
        v_new_json := to_jsonb(NEW);
        v_pk := COALESCE(v_new_json->>'id', v_old_json->>'id', '');

        IF v_old_json = v_new_json THEN
            RETURN NULL;
        END IF;

        SELECT COALESCE(array_agg(key ORDER BY key), ARRAY[]::TEXT[])
        INTO v_changed
        FROM jsonb_each(v_new_json) AS n
        FULL OUTER JOIN jsonb_each(v_old_json) AS o USING (key)
        WHERE n.value IS DISTINCT FROM o.value;
    ELSIF TG_OP = 'DELETE' THEN
        v_old_json := to_jsonb(OLD);
        v_pk := COALESCE(v_old_json->>'id', '');
    END IF;

    INSERT INTO audit_logs (
        table_name,
        row_pk,
        action,
        old_data,
        new_data,
        changed_cols,
        actor_type,
        actor_id,
        request_id
    )
    VALUES (
        TG_TABLE_NAME,
        v_pk,
        TG_OP,
        v_old_json,
        v_new_json,
        CASE WHEN TG_OP = 'UPDATE' THEN v_changed ELSE NULL END,
        v_actor_type,
        v_actor_id,
        v_request_id
    );

    RETURN NULL;
END;
$$;
