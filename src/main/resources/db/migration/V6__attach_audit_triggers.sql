CREATE TRIGGER trg_audit_menu_items
AFTER INSERT OR UPDATE OR DELETE ON menu_items
FOR EACH ROW EXECUTE FUNCTION fn_audit_row_change();

CREATE TRIGGER trg_audit_table_sessions
AFTER INSERT OR UPDATE OR DELETE ON table_sessions
FOR EACH ROW EXECUTE FUNCTION fn_audit_row_change();

CREATE TRIGGER trg_audit_order_items
AFTER INSERT OR UPDATE OR DELETE ON order_items
FOR EACH ROW EXECUTE FUNCTION fn_audit_row_change();

CREATE TRIGGER trg_audit_payments
AFTER INSERT OR UPDATE OR DELETE ON payments
FOR EACH ROW EXECUTE FUNCTION fn_audit_row_change();
