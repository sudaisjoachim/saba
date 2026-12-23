CREATE TABLE restaurant_operating_hours (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    restaurant_id UUID NOT NULL REFERENCES restaurants (id) ON DELETE CASCADE,
    day_of_week SMALLINT NOT NULL CHECK (day_of_week BETWEEN 1 AND 7),
    is_closed BOOLEAN NOT NULL DEFAULT FALSE,
    open_time TIME,
    close_time TIME,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT ck_operating_hours_interval CHECK (
        (is_closed AND open_time IS NULL AND close_time IS NULL)
        OR (NOT is_closed AND open_time IS NOT NULL AND close_time IS NOT NULL AND open_time <> close_time)
    )
);

CREATE INDEX idx_operating_hours_restaurant_day
    ON restaurant_operating_hours (restaurant_id, day_of_week, open_time);

CREATE UNIQUE INDEX uq_operating_hours_open_interval
    ON restaurant_operating_hours (restaurant_id, day_of_week, open_time)
    WHERE is_closed = FALSE;

CREATE UNIQUE INDEX uq_operating_hours_closed_day
    ON restaurant_operating_hours (restaurant_id, day_of_week)
    WHERE is_closed = TRUE;

CREATE TABLE restaurant_calendar_exceptions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    restaurant_id UUID NOT NULL REFERENCES restaurants (id) ON DELETE CASCADE,
    exception_date DATE NOT NULL,
    is_closed BOOLEAN NOT NULL,
    open_time TIME,
    close_time TIME,
    reason VARCHAR(255),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT ck_calendar_exception_hours CHECK (
        (is_closed AND open_time IS NULL AND close_time IS NULL)
        OR (NOT is_closed AND open_time IS NOT NULL AND close_time IS NOT NULL AND open_time <> close_time)
    ),
    CONSTRAINT uq_calendar_exception_restaurant_date UNIQUE (restaurant_id, exception_date)
);

CREATE INDEX idx_calendar_exceptions_restaurant_date
    ON restaurant_calendar_exceptions (restaurant_id, exception_date);

CREATE TRIGGER trg_audit_restaurant_operating_hours
AFTER INSERT OR UPDATE OR DELETE ON restaurant_operating_hours
FOR EACH ROW EXECUTE FUNCTION fn_audit_row_change();

CREATE TRIGGER trg_audit_restaurant_calendar_exceptions
AFTER INSERT OR UPDATE OR DELETE ON restaurant_calendar_exceptions
FOR EACH ROW EXECUTE FUNCTION fn_audit_row_change();
