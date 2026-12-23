package com.saba.api.order;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.util.UUID;

import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class OrderSubmissionIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @Transactional
    void pricesAndPersistsOrderFromCurrentMenuThenReplaysSameSubmission() throws Exception {
        Fixture fixture = createFixture();
        String request = request(fixture.menuItemId(), 2);

        var firstResponse = mockMvc.perform(post(orderPath(fixture.sessionId()))
                        .header("Idempotency-Key", "order-retry-1")
                        .header("X-Request-Id", "order-test-request")
                        .contentType(APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.roundNumber").value(1))
                .andExpect(jsonPath("$.sourceClient").value("WEB_QR"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.currencyCode").value("RWF"))
                .andExpect(jsonPath("$.subtotal").value(2400.0))
                .andExpect(jsonPath("$.taxAmount").value(432.0))
                .andExpect(jsonPath("$.total").value(2832.0))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].itemName").value("Rice bowl"))
                .andExpect(jsonPath("$.items[0].quantity").value(2))
                .andExpect(jsonPath("$.items[0].taxCode").value("A"))
                .andExpect(jsonPath("$.items[0].modifiers[0].label").value("Extra tofu"))
                .andReturn();

        String submissionId = com.jayway.jsonpath.JsonPath.read(
                firstResponse.getResponse().getContentAsString(), "$.id"
        );
        String orderItemId = com.jayway.jsonpath.JsonPath.read(
                firstResponse.getResponse().getContentAsString(), "$.items[0].id"
        ).toString();

        mockMvc.perform(post(orderPath(fixture.sessionId()))
                        .header("Idempotency-Key", "order-retry-1")
                        .contentType(APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(submissionId))
                .andExpect(jsonPath("$.items[0].id").value(Long.valueOf(orderItemId)));

        Integer submissionCount = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM order_submissions WHERE session_id = ?",
                Integer.class,
                fixture.sessionId()
        );
        Integer orderItemCount = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM order_items WHERE session_id = ?",
                Integer.class,
                fixture.sessionId()
        );
        org.junit.jupiter.api.Assertions.assertEquals(1, submissionCount);
        org.junit.jupiter.api.Assertions.assertEquals(1, orderItemCount);
    }

    @Test
    @Transactional
    void rejectsReuseOfIdempotencyKeyWithDifferentRequest() throws Exception {
        Fixture fixture = createFixture();
        String path = orderPath(fixture.sessionId());

        mockMvc.perform(post(path)
                        .header("Idempotency-Key", "same-key")
                        .contentType(APPLICATION_JSON)
                        .content(request(fixture.menuItemId(), 1)))
                .andExpect(status().isCreated());

        mockMvc.perform(post(path)
                        .header("Idempotency-Key", "same-key")
                        .contentType(APPLICATION_JSON)
                        .content(request(fixture.menuItemId(), 2)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_REQUEST"));
    }

    @Test
    @Transactional
    void blocksNewOrderWhenRestaurantHoursAreClosed() throws Exception {
        Fixture fixture = createFixture();
        jdbcTemplate.update(
                "UPDATE restaurant_operating_hours SET is_closed = TRUE, open_time = NULL, close_time = NULL " +
                        "WHERE restaurant_id = (SELECT restaurant_id FROM table_sessions WHERE id = ?)",
                fixture.sessionId()
        );

        mockMvc.perform(post(orderPath(fixture.sessionId()))
                        .header("Idempotency-Key", "closed-new-order")
                        .contentType(APPLICATION_JSON)
                        .content(request(fixture.menuItemId(), 1)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RESTAURANT_CLOSED"));
    }

    @Test
    @Transactional
    void replaysPriorIdempotentOrderAfterRestaurantCloses() throws Exception {
        Fixture fixture = createFixture();
        String request = request(fixture.menuItemId(), 1);
        var firstResponse = mockMvc.perform(post(orderPath(fixture.sessionId()))
                        .header("Idempotency-Key", "replay-after-close")
                        .contentType(APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isCreated())
                .andReturn();
        String submissionId = com.jayway.jsonpath.JsonPath.read(
                firstResponse.getResponse().getContentAsString(), "$.id"
        );
        jdbcTemplate.update(
                "UPDATE restaurant_operating_hours SET is_closed = TRUE, open_time = NULL, close_time = NULL " +
                        "WHERE restaurant_id = (SELECT restaurant_id FROM table_sessions WHERE id = ?)",
                fixture.sessionId()
        );

        mockMvc.perform(post(orderPath(fixture.sessionId()))
                        .header("Idempotency-Key", "replay-after-close")
                        .contentType(APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(submissionId));
    }

    @Test
    @Transactional
    void rejectsMissingIdempotencyKey() throws Exception {
        Fixture fixture = createFixture();

        mockMvc.perform(post(orderPath(fixture.sessionId()))
                        .contentType(APPLICATION_JSON)
                        .content(request(fixture.menuItemId(), 1)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_ORDER_REQUEST"));
    }

    @Test
    @Transactional
    void rejectsInvalidModifierSelection() throws Exception {
        Fixture fixture = createFixture();
        String request = """
                {"sourceClient":"WEB_QR","items":[{"menuItemId":"%s","quantity":1,"modifiers":[]}]}
                """.formatted(fixture.menuItemId());

        mockMvc.perform(post(orderPath(fixture.sessionId()))
                        .header("Idempotency-Key", "missing-required-modifier")
                        .contentType(APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_ORDER_REQUEST"));
    }

    @Test
    @Transactional
    void rejectsSessionThatIsNotOpen() throws Exception {
        Fixture fixture = createFixture();
        jdbcTemplate.update("UPDATE table_sessions SET status = 'BILLED' WHERE id = ?", fixture.sessionId());

        mockMvc.perform(post(orderPath(fixture.sessionId()))
                        .header("Idempotency-Key", "closed-session")
                        .contentType(APPLICATION_JSON)
                        .content(request(fixture.menuItemId(), 1)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE_TRANSITION"));
    }

    @Test
    @Transactional
    void rejectsUnavailableOrForeignRestaurantItem() throws Exception {
        Fixture fixture = createFixture();
        UUID foreignItemId = UUID.randomUUID();
        UUID foreignRestaurantId = UUID.randomUUID();
        UUID foreignCategoryId = UUID.randomUUID();
        jdbcTemplate.update(
                "INSERT INTO restaurants (id, name, country_code, currency_code, default_tax_rate, fiscal_provider_code) " +
                        "VALUES (?, 'Foreign restaurant', 'RW', 'RWF', 0.18, 'NONE')",
                foreignRestaurantId
        );
        jdbcTemplate.update(
                "INSERT INTO menu_categories (id, restaurant_id, name) VALUES (?, ?, 'Foreign category')",
                foreignCategoryId,
                foreignRestaurantId
        );
        jdbcTemplate.update(
                "INSERT INTO menu_items (id, restaurant_id, category_id, name, price, is_available) " +
                        "VALUES (?, ?, ?, 'Foreign item', 100, TRUE)",
                foreignItemId,
                foreignRestaurantId,
                foreignCategoryId
        );
        String request = """
                {"sourceClient":"WEB_QR","items":[{"menuItemId":"%s","quantity":1,"modifiers":[]}]}
                """.formatted(foreignItemId);

        mockMvc.perform(post(orderPath(fixture.sessionId()))
                        .header("Idempotency-Key", "foreign-item")
                        .contentType(APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MENU_ITEM_NOT_FOUND"));
    }

    private Fixture createFixture() {
        UUID restaurantId = UUID.randomUUID();
        UUID tableId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID categoryId = UUID.randomUUID();
        UUID menuItemId = UUID.randomUUID();
        UUID modifierGroupId = UUID.randomUUID();

        jdbcTemplate.update(
                "INSERT INTO restaurants (id, name, country_code, currency_code, default_tax_rate, fiscal_provider_code) " +
                        "VALUES (?, 'Order test restaurant', 'RW', 'RWF', 0.18, 'NONE')",
                restaurantId
        );
        for (DayOfWeek day : DayOfWeek.values()) {
            jdbcTemplate.update(
                    "INSERT INTO restaurant_operating_hours " +
                            "(restaurant_id, day_of_week, is_closed, open_time, close_time) " +
                            "VALUES (?, ?, FALSE, '00:00', '23:59:59')",
                    restaurantId,
                    day.getValue()
            );
        }
        jdbcTemplate.update(
                "INSERT INTO dining_tables (id, restaurant_id, table_number) VALUES (?, ?, 'T1')",
                tableId,
                restaurantId
        );
        jdbcTemplate.update(
                "INSERT INTO table_sessions (id, restaurant_id, table_id, tax_rate) VALUES (?, ?, ?, 0.18)",
                sessionId,
                restaurantId,
                tableId
        );
        jdbcTemplate.update(
                "INSERT INTO menu_categories (id, restaurant_id, name) VALUES (?, ?, 'Mains')",
                categoryId,
                restaurantId
        );
        jdbcTemplate.update(
                "INSERT INTO menu_items (id, restaurant_id, category_id, name, price, tax_rate, tax_code, is_available) " +
                        "VALUES (?, ?, ?, 'Rice bowl', 1000, NULL, 'A', TRUE)",
                menuItemId,
                restaurantId,
                categoryId
        );
        jdbcTemplate.update(
                "INSERT INTO modifier_groups (id, menu_item_id, name, min_select, max_select, options_json) " +
                        "VALUES (?, ?, 'Add-ons', 1, 1, ?::jsonb)",
                modifierGroupId,
                menuItemId,
                "[{\"code\":\"TOFU\",\"label\":\"Extra tofu\",\"price_delta\":200}]"
        );
        return new Fixture(sessionId, menuItemId);
    }

    private String request(UUID menuItemId, int quantity) {
        return """
                {"sourceClient":"WEB_QR","items":[{"menuItemId":"%s","quantity":%d,"modifiers":[{"groupId":"%s","optionCode":"TOFU"}]}]}
                """.formatted(menuItemId, quantity, modifierGroupIdFor(menuItemId));
    }

    private UUID modifierGroupIdFor(UUID menuItemId) {
        return jdbcTemplate.queryForObject(
                "SELECT id FROM modifier_groups WHERE menu_item_id = ?",
                UUID.class,
                menuItemId
        );
    }

    private String orderPath(UUID sessionId) {
        return "/api/v1/sessions/%s/orders".formatted(sessionId);
    }

    private record Fixture(UUID sessionId, UUID menuItemId) {
    }
}

