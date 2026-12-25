package com.saba.api.menu;

import com.saba.api.security.TestSecuritySupport;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.http.MediaType.APPLICATION_JSON;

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
    @Transactional
    void managerCanListAndRestoreInactiveMenuDataWithinTheirRestaurant() throws Exception {
        UUID restaurantId = UUID.randomUUID();
        UUID otherRestaurantId = UUID.randomUUID();
        UUID categoryId = UUID.randomUUID();
        UUID itemId = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO restaurants (id, name, country_code, currency_code, default_tax_rate, timezone, fiscal_provider_code)
                VALUES (?, 'Menu administration', 'RW', 'RWF', 0, 'Africa/Kigali', 'NONE'),
                       (?, 'Other restaurant', 'RW', 'RWF', 0, 'Africa/Kigali', 'NONE')
                """, restaurantId, otherRestaurantId);
        jdbcTemplate.update("""
                INSERT INTO menu_categories (id, restaurant_id, name, is_active)
                VALUES (?, ?, 'Archived', FALSE), (?, ?, 'Other', FALSE)
                """, categoryId, restaurantId, UUID.randomUUID(), otherRestaurantId);
        jdbcTemplate.update("""
                INSERT INTO menu_items (id, restaurant_id, category_id, name, price, is_available)
                VALUES (?, ?, ?, 'Unavailable', 100, FALSE)
                """, itemId, restaurantId, categoryId);

        String base = "/api/v1/restaurants/" + restaurantId + "/menu";
        mockMvc.perform(get(base + "/categories").with(TestSecuritySupport.staff(restaurantId, "MANAGER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].active").value(false))
                .andExpect(jsonPath("$[0].createdAt").isNotEmpty())
                .andExpect(jsonPath("$[0].updatedAt").isNotEmpty());
        mockMvc.perform(get(base + "/items").with(TestSecuritySupport.staff(restaurantId, "MANAGER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].available").value(false))
                .andExpect(jsonPath("$[0].createdAt").isNotEmpty());
        mockMvc.perform(get(base + "/items").with(TestSecuritySupport.staff(restaurantId, "EMPLOYEE")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(base + "/categories").with(TestSecuritySupport.staff(otherRestaurantId, "MANAGER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(base + "/items")).andExpect(status().isUnauthorized());

        var restoredCategory = mockMvc.perform(put(base + "/categories/" + categoryId)
                        .with(TestSecuritySupport.staff(restaurantId, "MANAGER"))
                        .header("X-Request-Id", "restore-category")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"name":"Archived","sortOrder":0,"active":true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.updatedAt").isNotEmpty())
                .andReturn();
        String updatedAt = com.jayway.jsonpath.JsonPath.read(restoredCategory.getResponse().getContentAsString(), "$.updatedAt");
        java.time.Instant storedUpdatedAt = jdbcTemplate.queryForObject(
                "SELECT updated_at FROM menu_categories WHERE id = ?",
                (resultSet, rowNumber) -> resultSet.getTimestamp(1).toInstant(), categoryId);
        org.junit.jupiter.api.Assertions.assertEquals(storedUpdatedAt, java.time.Instant.parse(updatedAt));
        mockMvc.perform(put(base + "/items/" + itemId)
                        .with(TestSecuritySupport.staff(restaurantId, "MANAGER"))
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"categoryId":"%s","name":"Unavailable","price":100,"available":true,"sortOrder":0}
                                """.formatted(categoryId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(true));
        mockMvc.perform(get(base))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.categories[0].items[0].id").value(itemId.toString()));

        org.junit.jupiter.api.Assertions.assertEquals(1, jdbcTemplate.queryForObject("""
                SELECT count(*) FROM audit_logs
                WHERE table_name = 'menu_categories' AND row_pk = ? AND action = 'UPDATE'
                  AND actor_type = 'STAFF' AND actor_id IS NOT NULL AND request_id = 'restore-category'
                """, Integer.class, categoryId.toString()));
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
