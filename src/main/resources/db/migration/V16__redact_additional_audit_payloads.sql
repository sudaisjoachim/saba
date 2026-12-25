CREATE OR REPLACE FUNCTION fn_audit_row_change()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    v_pk TEXT;
    v_old_json JSONB;
    v_new_json JSONB;
    v_excluded TEXT[] := ARRAY[
        'qr_token_hash', 'idempotency_key', 'request_hash',
        'signature', 'qr_payload', 'payload', 'request_payload', 'response_payload'
    ];
    v_actor_type TEXT := NULLIF(current_setting('app.actor_type', TRUE), '');
    v_actor_id TEXT := NULLIF(current_setting('app.actor_id', TRUE), '');
    v_request_id TEXT := NULLIF(current_setting('app.request_id', TRUE), '');
    v_changed TEXT[] := ARRAY[]::TEXT[];
BEGIN
    IF TG_OP = 'UPDATE' AND OLD IS NOT DISTINCT FROM NEW THEN
        RETURN NULL;
    END IF;

    IF TG_OP <> 'INSERT' THEN
        v_old_json := to_jsonb(OLD) - v_excluded;
    END IF;
    IF TG_OP <> 'DELETE' THEN
        v_new_json := to_jsonb(NEW) - v_excluded;
    END IF;
    v_pk := COALESCE(v_new_json->>'id', v_old_json->>'id',
                     v_new_json->>'restaurant_id', v_old_json->>'restaurant_id', '');

    IF TG_OP = 'UPDATE' THEN
        SELECT COALESCE(array_agg(key ORDER BY key), ARRAY[]::TEXT[])
        INTO v_changed
        FROM jsonb_each(v_new_json) AS n
        FULL OUTER JOIN jsonb_each(v_old_json) AS o USING (key)
        WHERE n.value IS DISTINCT FROM o.value;
    END IF;

    INSERT INTO audit_logs (table_name, row_pk, action, old_data, new_data, changed_cols,
                            actor_type, actor_id, request_id)
    VALUES (TG_TABLE_NAME, v_pk, TG_OP, v_old_json, v_new_json,
            CASE WHEN TG_OP = 'UPDATE' THEN v_changed ELSE NULL END,
            v_actor_type, v_actor_id, v_request_id);
    RETURN NULL;
END;
$$;
