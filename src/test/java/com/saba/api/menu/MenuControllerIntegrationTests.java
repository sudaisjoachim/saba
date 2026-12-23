package com.saba.api.menu;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class MenuControllerIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @Transactional
    void returnsAvailableMenuItemsAndTheirModifiers() throws Exception {
        UUID restaurantId = UUID.randomUUID();
        UUID categoryId = UUID.randomUUID();
        UUID inactiveCategoryId = UUID.randomUUID();
        UUID menuItemId = UUID.randomUUID();
        UUID modifierGroupId = UUID.randomUUID();

        jdbcTemplate.update(
                """
                INSERT INTO restaurants
                    (id, name, country_code, currency_code, default_tax_rate, timezone, fiscal_provider_code)
                VALUES (?, 'Menu test restaurant', 'RW', 'RWF', 0, 'Africa/Kigali', 'RRA_VSDC')
                """,
                restaurantId
        );
        jdbcTemplate.update(
                """
                INSERT INTO menu_categories (id, restaurant_id, name, sort_order, is_active)
                VALUES (?, ?, 'Main dishes', 1, TRUE)
                """,
                categoryId,
                restaurantId
        );
        jdbcTemplate.update(
                """
                INSERT INTO menu_categories (id, restaurant_id, name, sort_order, is_active)
                VALUES (?, ?, 'Archived category', 2, FALSE)
                """,
                inactiveCategoryId,
                restaurantId
        );
        jdbcTemplate.update(
                """
                INSERT INTO menu_items
                    (id, restaurant_id, category_id, sku, name, description, price, tax_rate, tax_code, is_available, sort_order)
                VALUES (?, ?, ?, 'RICE-01', 'Rice bowl', 'Steamed rice with vegetables',
                        2500.00, 0.1800, 'A', TRUE, 1)
                """,
                menuItemId,
                restaurantId,
                categoryId
        );
        jdbcTemplate.update(
                """
                INSERT INTO modifier_groups
                    (id, menu_item_id, name, min_select, max_select, options_json, sort_order)
                VALUES (?, ?, 'Spice level', 1, 1, ?::jsonb, 1)
                """,
                modifierGroupId,
                menuItemId,
                """
                [{"code":"MILD","label":"Mild","price_delta":0}]
                """
        );
        jdbcTemplate.update(
                """
                INSERT INTO menu_items
                    (restaurant_id, category_id, name, price, is_available, sort_order)
                VALUES (?, ?, 'Unavailable item', 100.00, FALSE, 2)
                """,
                restaurantId,
                categoryId
        );

        mockMvc.perform(get("/api/v1/restaurants/{restaurantId}/menu", restaurantId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.restaurantId").value(restaurantId.toString()))
                .andExpect(jsonPath("$.currencyCode").value("RWF"))
                .andExpect(jsonPath("$.categories.length()").value(1))
                .andExpect(jsonPath("$.categories[0].name").value("Main dishes"))
                .andExpect(jsonPath("$.categories[0].items.length()").value(1))
                .andExpect(jsonPath("$.categories[0].items[0].id").value(menuItemId.toString()))
                .andExpect(jsonPath("$.categories[0].items[0].taxCode").value("A"))
                .andExpect(jsonPath("$.categories[0].items[0].price").value(2500.0))
                .andExpect(jsonPath("$.categories[0].items[0].modifierGroups[0].id").value(modifierGroupId.toString()))
                .andExpect(jsonPath("$.categories[0].items[0].modifierGroups[0].options[0].code").value("MILD"));
    }

    @Test
    void unknownRestaurantReturnsStandardNotFoundError() throws Exception {
        UUID restaurantId = UUID.randomUUID();
        mockMvc.perform(get("/api/v1/restaurants/{restaurantId}/menu", restaurantId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESTAURANT_NOT_FOUND"))
                .andExpect(jsonPath("$.path").value("/api/v1/restaurants/" + restaurantId + "/menu"));
    }

    @Test
    void invalidRestaurantIdReturnsStandardBadRequestError() throws Exception {
        mockMvc.perform(get("/api/v1/restaurants/not-a-uuid/menu"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PARAMETER"))
                .andExpect(jsonPath("$.path").value("/api/v1/restaurants/not-a-uuid/menu"));
    }

    @Test
    void localProfileServesOpenApiAndSwaggerUi() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("Saba API"));

        mockMvc.perform(get("/swagger-ui/index.html"))
                .andExpect(status().isOk());
    }
}
