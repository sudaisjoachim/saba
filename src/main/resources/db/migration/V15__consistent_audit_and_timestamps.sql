-- Historical creation/update times that were never recorded remain unknown.
ALTER TABLE restaurant_receipt_settings ADD COLUMN created_at TIMESTAMPTZ;
ALTER TABLE restaurant_receipt_settings ALTER COLUMN created_at SET DEFAULT NOW();
ALTER TABLE modifier_groups ADD COLUMN updated_at TIMESTAMPTZ;
ALTER TABLE modifier_groups ALTER COLUMN updated_at SET DEFAULT NOW();
ALTER TABLE restaurant_operating_hours ADD COLUMN updated_at TIMESTAMPTZ;
ALTER TABLE restaurant_operating_hours ALTER COLUMN updated_at SET DEFAULT NOW();
ALTER TABLE restaurant_calendar_exceptions ADD COLUMN updated_at TIMESTAMPTZ;
ALTER TABLE restaurant_calendar_exceptions ALTER COLUMN updated_at SET DEFAULT NOW();

CREATE FUNCTION fn_set_updated_at()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    IF NEW IS DISTINCT FROM OLD THEN
        NEW.updated_at := clock_timestamp();
    END IF;
    RETURN NEW;
END;
$$;

DO $$
DECLARE
    table_name TEXT;
BEGIN
    FOREACH table_name IN ARRAY ARRAY[
        'restaurants', 'dining_tables', 'menu_categories', 'menu_items', 'modifier_groups',
        'table_sessions', 'order_items', 'payments', 'restaurant_payment_providers',
        'fiscal_submissions', 'restaurant_receipt_settings', 'restaurant_operating_hours',
        'restaurant_calendar_exceptions', 'kitchen_pos_outbox'
    ] LOOP
        EXECUTE format('CREATE TRIGGER trg_set_updated_at BEFORE UPDATE ON %I '
            'FOR EACH ROW EXECUTE FUNCTION fn_set_updated_at()', table_name);
    END LOOP;
END;
$$;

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
        'signature', 'request_payload', 'response_payload'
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

DO $$
DECLARE
    table_name TEXT;
BEGIN
    FOREACH table_name IN ARRAY ARRAY[
        'restaurants', 'dining_tables', 'menu_categories', 'modifier_groups',
        'restaurant_payment_providers', 'fiscal_submissions'
    ] LOOP
        EXECUTE format('CREATE TRIGGER trg_audit_%I AFTER INSERT OR UPDATE OR DELETE ON %I '
            'FOR EACH ROW EXECUTE FUNCTION fn_audit_row_change()', table_name, table_name);
    END LOOP;
END;
$$;
