CREATE TABLE menu_categories (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    restaurant_id UUID NOT NULL REFERENCES restaurants (id) ON DELETE RESTRICT,
    name TEXT NOT NULL,
    sort_order INT NOT NULL DEFAULT 0,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_menu_categories_id_restaurant
        UNIQUE (id, restaurant_id)
);

CREATE INDEX idx_menu_categories_restaurant_sort
    ON menu_categories (restaurant_id, sort_order)
    WHERE is_active = TRUE;

CREATE TABLE menu_items (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    restaurant_id UUID NOT NULL REFERENCES restaurants (id) ON DELETE RESTRICT,
    category_id UUID NOT NULL,
    sku VARCHAR(40),
    name TEXT NOT NULL,
    description TEXT,
    image_url TEXT,
    price NUMERIC(10, 2) NOT NULL CHECK (price >= 0),
    tax_rate NUMERIC(5, 4)
        CHECK (tax_rate IS NULL OR (tax_rate >= 0 AND tax_rate <= 1)),
    is_available BOOLEAN NOT NULL DEFAULT TRUE,
    sort_order INT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_menu_items_category_restaurant
        FOREIGN KEY (category_id, restaurant_id)
        REFERENCES menu_categories (id, restaurant_id)
        ON DELETE RESTRICT
);

CREATE INDEX idx_menu_items_category_sort
    ON menu_items (category_id, sort_order)
    WHERE is_available = TRUE;

CREATE INDEX idx_menu_items_restaurant ON menu_items (restaurant_id);

CREATE TABLE modifier_groups (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    menu_item_id UUID NOT NULL REFERENCES menu_items (id) ON DELETE CASCADE,
    name TEXT NOT NULL,
    min_select INT NOT NULL DEFAULT 0 CHECK (min_select >= 0),
    max_select INT CHECK (max_select IS NULL OR max_select >= min_select),
    options_json JSONB NOT NULL DEFAULT '[]'::jsonb,
    sort_order INT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_modifier_groups_item
    ON modifier_groups (menu_item_id, sort_order);
