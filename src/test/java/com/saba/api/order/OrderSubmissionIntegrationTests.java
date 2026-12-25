package com.saba.api.order;

import com.saba.api.domain.enums.OrderSourceClient;
import com.saba.api.dto.request.ModifierSelectionRequest;
import com.saba.api.dto.request.OrderLineRequest;
import com.saba.api.dto.request.OrderSubmissionRequest;
import com.saba.api.service.order.OrderSubmissionService;
import com.saba.api.service.integration.KitchenPosOutboxService;
import com.saba.api.security.TestSecuritySupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import jakarta.persistence.EntityManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.Instant;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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

    @Autowired
    private KitchenPosOutboxService kitchenPosOutboxService;

    @Autowired
    private OrderSubmissionService orderSubmissionService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private EntityManager entityManager;

    @Test
    @Transactional
    void pricesAndPersistsOrderFromCurrentMenuThenReplaysSameSubmission() throws Exception {
        Fixture fixture = createFixture();
        String request = request(fixture.menuItemId(), 2);

        var firstResponse = mockMvc.perform(post(orderPath(fixture.sessionId()))
                        .header("Idempotency-Key", "order-retry-1")
                        .header("X-Table-Token", fixture.tableToken())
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
                        .header("X-Table-Token", fixture.tableToken())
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
        Integer outboxCount = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM kitchen_pos_outbox WHERE submission_id = ?",
                Integer.class,
                UUID.fromString(submissionId)
        );
        String outboxStatus = jdbcTemplate.queryForObject(
                "SELECT status FROM kitchen_pos_outbox WHERE submission_id = ?",
                String.class,
                UUID.fromString(submissionId)
        );
        org.junit.jupiter.api.Assertions.assertEquals(1, submissionCount);
        org.junit.jupiter.api.Assertions.assertEquals(1, orderItemCount);
        org.junit.jupiter.api.Assertions.assertEquals(1, outboxCount);
        org.junit.jupiter.api.Assertions.assertEquals("PENDING", outboxStatus);
        org.junit.jupiter.api.Assertions.assertEquals(1, jdbcTemplate.queryForObject("""
                SELECT count(*) FROM audit_logs a
                JOIN kitchen_pos_outbox o ON a.row_pk = o.id::text
                WHERE a.table_name = 'kitchen_pos_outbox' AND o.submission_id = ?
                  AND a.action = 'INSERT'
                  AND NOT jsonb_exists(a.new_data, 'payload')
                  AND NOT jsonb_exists(a.new_data, 'idempotency_key')
                """, Integer.class, UUID.fromString(submissionId)));
    }

    @Test
    @Transactional
    void manualRetryResetsExhaustedAttemptCountAndSchedulesNewDelivery() throws Exception {
        Fixture fixture = createFixture();
        var response = mockMvc.perform(post(orderPath(fixture.sessionId()))
                        .header("Idempotency-Key", "retry-exhausted-order")
                        .header("X-Table-Token", fixture.tableToken())
                        .contentType(APPLICATION_JSON)
                        .content(request(fixture.menuItemId(), 1)))
                .andExpect(status().isCreated())
                .andReturn();
        UUID submissionId = UUID.fromString(com.jayway.jsonpath.JsonPath.read(
                response.getResponse().getContentAsString(), "$.id"
        ));
        UUID outboxId = jdbcTemplate.queryForObject(
                "SELECT id FROM kitchen_pos_outbox WHERE submission_id = ?",
                UUID.class,
                submissionId
        );
        jdbcTemplate.update(
                "UPDATE kitchen_pos_outbox SET status = 'FAILED', attempt_count = 8, " +
                        "last_error = 'Maximum delivery attempts reached.', claimed_until = NOW() + INTERVAL '5 minutes' " +
                        "WHERE id = ?",
                outboxId
        );
        Instant retryRequestedAt = Instant.now();

        var retry = kitchenPosOutboxService.retry(outboxId, "manual-retry-test");

        org.junit.jupiter.api.Assertions.assertEquals("RETRYING", retry.status());
        org.junit.jupiter.api.Assertions.assertEquals(0, retry.attemptCount());
        org.junit.jupiter.api.Assertions.assertTrue(retry.nextAttemptAt().isAfter(retryRequestedAt.plusSeconds(29)));
        org.junit.jupiter.api.Assertions.assertTrue(retry.nextAttemptAt().isBefore(Instant.now().plusSeconds(31)));
        org.junit.jupiter.api.Assertions.assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT attempt_count FROM kitchen_pos_outbox WHERE id = ?", Integer.class, outboxId
        ));
        org.junit.jupiter.api.Assertions.assertNull(jdbcTemplate.queryForObject(
                "SELECT last_error FROM kitchen_pos_outbox WHERE id = ?", String.class, outboxId
        ));
        org.junit.jupiter.api.Assertions.assertNull(jdbcTemplate.queryForObject(
                "SELECT claimed_until FROM kitchen_pos_outbox WHERE id = ?", java.sql.Timestamp.class, outboxId
        ));
    }

    @Test
    void rollsBackOrderItemsAndOutboxTogetherWhenSubmissionTransactionFails() {
        Fixture fixture = createFixture();
        OrderSubmissionRequest request = new OrderSubmissionRequest(
                OrderSourceClient.WEB_QR,
                List.of(new OrderLineRequest(
                        fixture.menuItemId(),
                        1,
                        null,
                        List.of(new ModifierSelectionRequest(
                                modifierGroupIdFor(fixture.menuItemId()), "TOFU"
                        ))
                ))
        );
        var transactionTemplate = new TransactionTemplate(transactionManager);

        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class, () ->
                transactionTemplate.executeWithoutResult(transactionStatus -> {
                    orderSubmissionService.submit(
                            fixture.sessionId(), "rollback-test", request, fixture.tableToken(), "rollback-test"
                    );
                    throw new IllegalStateException("Force the submission transaction to roll back.");
                })
        );

        Integer submissionCount = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM order_submissions WHERE session_id = ?", Integer.class, fixture.sessionId()
        );
        Integer orderItemCount = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM order_items WHERE session_id = ?", Integer.class, fixture.sessionId()
        );
        Integer outboxCount = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM kitchen_pos_outbox WHERE session_id = ?", Integer.class, fixture.sessionId()
        );
        org.junit.jupiter.api.Assertions.assertEquals(0, submissionCount);
        org.junit.jupiter.api.Assertions.assertEquals(0, orderItemCount);
        org.junit.jupiter.api.Assertions.assertEquals(0, outboxCount);
    }

    @Test
    @Transactional
    void rejectsReuseOfIdempotencyKeyWithDifferentRequest() throws Exception {
        Fixture fixture = createFixture();
        String path = orderPath(fixture.sessionId());

        mockMvc.perform(post(path)
                        .header("Idempotency-Key", "same-key")
                        .header("X-Table-Token", fixture.tableToken())
                        .contentType(APPLICATION_JSON)
                        .content(request(fixture.menuItemId(), 1)))
                .andExpect(status().isCreated());

        mockMvc.perform(post(path)
                        .header("Idempotency-Key", "same-key")
                        .header("X-Table-Token", fixture.tableToken())
                        .contentType(APPLICATION_JSON)
                        .content(request(fixture.menuItemId(), 2)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_REQUEST"));
    }

    @Test
    @Transactional
    void rejectsRotatedAndCrossTableTokensBeforeReturningIdempotentReplay() throws Exception {
        Fixture fixture = createFixture();
        String body = request(fixture.menuItemId(), 1);
        var first = mockMvc.perform(post(orderPath(fixture.sessionId()))
                        .header("Idempotency-Key", "secured-replay")
                        .header("X-Table-Token", fixture.tableToken())
                        .contentType(APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        String submissionId = com.jayway.jsonpath.JsonPath.read(
                first.getResponse().getContentAsString(), "$.id"
        );

        String rotatedToken = TestSecuritySupport.provisionTableToken(jdbcTemplate, tableIdFor(fixture.sessionId()));
        entityManager.clear();
        org.junit.jupiter.api.Assertions.assertEquals(3, jdbcTemplate.queryForObject(
                "SELECT qr_token_version FROM dining_tables WHERE id = ?", Integer.class,
                tableIdFor(fixture.sessionId())
        ));
        org.junit.jupiter.api.Assertions.assertEquals(
                HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                        .digest(rotatedToken.getBytes(StandardCharsets.UTF_8))),
                jdbcTemplate.queryForObject("SELECT encode(qr_token_hash, 'hex') FROM dining_tables WHERE id = ?",
                        String.class, tableIdFor(fixture.sessionId()))
        );
        Fixture anotherTable = createFixture();
        mockMvc.perform(post(orderPath(fixture.sessionId()))
                        .header("Idempotency-Key", "secured-replay")
                        .header("X-Table-Token", fixture.tableToken())
                        .contentType(APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_GUEST_CREDENTIAL"));
        mockMvc.perform(post(orderPath(fixture.sessionId()))
                        .header("Idempotency-Key", "secured-replay")
                        .header("X-Table-Token", anotherTable.tableToken())
                        .contentType(APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post(orderPath(fixture.sessionId()))
                        .header("Idempotency-Key", "secured-replay")
                        .header("X-Table-Token", rotatedToken)
                        .contentType(APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(submissionId));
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
                        .header("X-Table-Token", fixture.tableToken())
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
                        .header("X-Table-Token", fixture.tableToken())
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
                        .header("X-Table-Token", fixture.tableToken())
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
                        .header("X-Table-Token", fixture.tableToken())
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
                        .header("X-Table-Token", fixture.tableToken())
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
                        .header("X-Table-Token", fixture.tableToken())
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
                        .header("X-Table-Token", fixture.tableToken())
                        .contentType(APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MENU_ITEM_NOT_FOUND"));
    }

    @Test
    @Transactional
    void listsSessionOrdersAndSupportsStatusTransitionAndCancellation() throws Exception {
        Fixture fixture = createFixture();
        var submitted = mockMvc.perform(post(orderPath(fixture.sessionId()))
                        .header("Idempotency-Key", "management-order")
                        .header("X-Table-Token", fixture.tableToken())
                        .contentType(APPLICATION_JSON)
                        .content(request(fixture.menuItemId(), 1)))
                .andExpect(status().isCreated())
                .andReturn();
        String submissionId = com.jayway.jsonpath.JsonPath.read(
                submitted.getResponse().getContentAsString(), "$.id"
        );
        Long itemId = Long.valueOf(com.jayway.jsonpath.JsonPath.read(
                submitted.getResponse().getContentAsString(), "$.items[0].id"
        ).toString());

        mockMvc.perform(get(orderPath(fixture.sessionId()) + "?page=0&size=20")
                        .header("X-Table-Token", fixture.tableToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(submissionId))
                .andExpect(jsonPath("$.content[0].items[0].status").value("PENDING"));

        mockMvc.perform(patch(orderPath(fixture.sessionId())
                        + "/" + submissionId + "/items/" + itemId + "/status")
                        .with(TestSecuritySupport.staff(fixture.restaurantId(), "EMPLOYEE"))
                        .header("X-Request-Id", "status-test")
                        .contentType(APPLICATION_JSON)
                        .content("{\"status\":\"SUBMITTED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMITTED"));

        mockMvc.perform(post(orderPath(fixture.sessionId())
                        + "/" + submissionId + "/items/" + itemId + "/cancel")
                        .with(TestSecuritySupport.staff(fixture.restaurantId(), "EMPLOYEE"))
                        .header("X-Request-Id", "cancel-test"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        mockMvc.perform(post(orderPath(fixture.sessionId())
                        + "/" + submissionId + "/items/" + itemId + "/cancel")
                        .with(TestSecuritySupport.staff(fixture.restaurantId(), "EMPLOYEE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
    }

    @Test
    @Transactional
    void rejectsInvalidStatusTransitionAndUnknownOrderItem() throws Exception {
        Fixture fixture = createFixture();
        var submitted = mockMvc.perform(post(orderPath(fixture.sessionId()))
                        .header("Idempotency-Key", "management-invalid")
                        .header("X-Table-Token", fixture.tableToken())
                        .contentType(APPLICATION_JSON)
                        .content(request(fixture.menuItemId(), 1)))
                .andExpect(status().isCreated())
                .andReturn();
        String submissionId = com.jayway.jsonpath.JsonPath.read(
                submitted.getResponse().getContentAsString(), "$.id"
        );
        Long itemId = Long.valueOf(com.jayway.jsonpath.JsonPath.read(
                submitted.getResponse().getContentAsString(), "$.items[0].id"
        ).toString());

        mockMvc.perform(patch(orderPath(fixture.sessionId())
                        + "/" + submissionId + "/items/" + itemId + "/status")
                        .with(TestSecuritySupport.staff(fixture.restaurantId(), "EMPLOYEE"))
                        .contentType(APPLICATION_JSON)
                        .content("{\"status\":\"SERVED\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE_TRANSITION"));

        mockMvc.perform(patch(orderPath(fixture.sessionId())
                        + "/" + submissionId + "/items/999999999/status")
                        .with(TestSecuritySupport.staff(fixture.restaurantId(), "EMPLOYEE"))
                        .contentType(APPLICATION_JSON)
                        .content("{\"status\":\"SUBMITTED\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ORDER_ITEM_NOT_FOUND"));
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
        String tableToken = TestSecuritySupport.provisionTableToken(jdbcTemplate, tableId);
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
        return new Fixture(sessionId, menuItemId, restaurantId, tableToken);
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

    private UUID tableIdFor(UUID sessionId) {
        return jdbcTemplate.queryForObject("SELECT table_id FROM table_sessions WHERE id = ?", UUID.class, sessionId);
    }

    private String orderPath(UUID sessionId) {
        return "/api/v1/sessions/%s/orders".formatted(sessionId);
    }

    private record Fixture(UUID sessionId, UUID menuItemId, UUID restaurantId, String tableToken) {
    }
}