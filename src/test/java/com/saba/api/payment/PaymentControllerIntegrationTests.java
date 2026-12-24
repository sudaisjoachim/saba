package com.saba.api.payment;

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

import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class PaymentControllerIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @Transactional
    void acceptsPartialPaymentAndIssuesReceipt() throws Exception {
        UUID restaurantId = createRestaurant();
        UUID tableId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        jdbcTemplate.update("INSERT INTO dining_tables (id, restaurant_id, table_number) VALUES (?, ?, 'P1')", tableId, restaurantId);
        String tableToken = TestSecuritySupport.provisionTableToken(jdbcTemplate, tableId);
        jdbcTemplate.update("INSERT INTO table_sessions (id, restaurant_id, table_id, status, tax_rate) VALUES (?, ?, ?, 'OPEN', 0.18)", sessionId, restaurantId, tableId);
        jdbcTemplate.update("""
                INSERT INTO order_submissions
                    (id, session_id, round_number, idempotency_key, request_hash, source_client, currency_code, subtotal, tax_amount, total)
                VALUES (?, ?, 1, 'order-idempotency', ?, 'WEB_QR', 'RWF', 1000.00, 180.00, 1180.00)
                """, UUID.randomUUID(), sessionId, "1".repeat(64));

        mockMvc.perform(post("/api/v1/sessions/" + sessionId + "/payments")
                        .header("Idempotency-Key", "payment-without-employee")
                        .contentType(APPLICATION_JSON)
                        .content("{\"amount\":500.00,\"method\":\"CASH\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));

        mockMvc.perform(post("/api/v1/sessions/" + sessionId + "/payments")
                        .with(TestSecuritySupport.staff(restaurantId, "EMPLOYEE"))
                        .header("Idempotency-Key", "payment-1")
                        .contentType(APPLICATION_JSON)
                        .content("{\"amount\":500.00,\"method\":\"CASH\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.remainingBalance").value(680.0));

        var finalPayment = mockMvc.perform(post("/api/v1/sessions/" + sessionId + "/payments")
                        .with(TestSecuritySupport.staff(restaurantId, "EMPLOYEE"))
                        .header("Idempotency-Key", "payment-2")
                        .contentType(APPLICATION_JSON)
                        .content("{\"amount\":680.00,\"method\":\"CASH\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.remainingBalance").value(0.0))
                .andReturn();
        String paymentId = com.jayway.jsonpath.JsonPath.read(finalPayment.getResponse().getContentAsString(), "$.id");

        var receipt = mockMvc.perform(get("/api/v1/sessions/" + sessionId + "/receipt")
                        .header("X-Table-Token", tableToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sessionId").value(sessionId.toString()))
                .andExpect(jsonPath("$.paymentId").value(paymentId))
                .andExpect(jsonPath("$.snapshot.receiptSettings.legalName").value("Payment Test Ltd"))
                .andReturn();
        String receiptId = com.jayway.jsonpath.JsonPath.read(
                receipt.getResponse().getContentAsString(), "$.id"
        );
        mockMvc.perform(get("/api/v1/receipts/" + receiptId).header("X-Table-Token", tableToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(receiptId));
        mockMvc.perform(get("/api/v1/receipts/" + receiptId).header("X-Table-Token", "v2.invalid"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_GUEST_CREDENTIAL"));
    }

    @Test
    @Transactional
    void rejectsOverpaymentAndMissingMobileMoneyProvider() throws Exception {
        UUID restaurantId = createRestaurant();
        UUID tableId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        jdbcTemplate.update("INSERT INTO dining_tables (id, restaurant_id, table_number) VALUES (?, ?, 'P2')", tableId, restaurantId);
        jdbcTemplate.update("INSERT INTO table_sessions (id, restaurant_id, table_id, status, tax_rate) VALUES (?, ?, ?, 'OPEN', 0.18)", sessionId, restaurantId, tableId);
        jdbcTemplate.update("""
                INSERT INTO order_submissions
                    (id, session_id, round_number, idempotency_key, request_hash, source_client, currency_code, subtotal, tax_amount, total)
                VALUES (?, ?, 1, 'order-c', ?, 'WEB_QR', 'RWF', 1000.00, 180.00, 1180.00)
                """, UUID.randomUUID(), sessionId, "4".repeat(64));

        mockMvc.perform(post("/api/v1/sessions/" + sessionId + "/payments")
                        .with(TestSecuritySupport.staff(restaurantId, "EMPLOYEE"))
                        .header("Idempotency-Key", "bad-mobile")
                        .contentType(APPLICATION_JSON)
                        .content("{\"amount\":100.00,\"method\":\"MOBILE_MONEY\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAYMENT_REQUEST"));

        mockMvc.perform(post("/api/v1/sessions/" + sessionId + "/payments")
                        .with(TestSecuritySupport.staff(restaurantId, "EMPLOYEE"))
                        .header("Idempotency-Key", "overpay")
                        .contentType(APPLICATION_JSON)
                        .content("{\"amount\":1181.00,\"method\":\"CASH\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAYMENT_REQUEST"));
    }

    private UUID createRestaurant() {
        UUID restaurantId = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO restaurants
                    (id, name, country_code, currency_code, default_tax_rate, timezone, fiscal_provider_code)
                VALUES (?, 'Payment test restaurant', 'RW', 'RWF', 0.18, 'Africa/Kigali', 'NONE')
                """, restaurantId);
        jdbcTemplate.update("""
                INSERT INTO restaurant_receipt_settings
                    (restaurant_id, legal_name, display_name, logo_url)
                VALUES (?, 'Payment Test Ltd', 'Payment Test', 'https://cdn.example.com/logo.webp')
                """, restaurantId);
        return restaurantId;
    }
}