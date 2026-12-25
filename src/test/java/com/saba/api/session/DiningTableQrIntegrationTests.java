package com.saba.api.session;

import com.saba.api.security.TestSecuritySupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.DayOfWeek;
import java.util.HexFormat;
import java.util.UUID;

import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class DiningTableQrIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @Transactional
    void managerCanIssueAndRotateCredentialAndOldTokenStopsWorking() throws Exception {
        Fixture fixture = createFixture();
        String rotatePath = "/api/v1/restaurants/%s/tables/%s/qr-token/rotate"
                .formatted(fixture.restaurantId(), fixture.tableId());

        var firstRotation = mockMvc.perform(post(rotatePath)
                        .with(TestSecuritySupport.staff(fixture.restaurantId(), "MANAGER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenVersion").value(2))
                .andExpect(jsonPath("$.tableToken").isNotEmpty())
                .andReturn();
        String firstToken = com.jayway.jsonpath.JsonPath.read(
                firstRotation.getResponse().getContentAsString(), "$.tableToken"
        );
        var secondRotation = mockMvc.perform(post(rotatePath)
                        .with(TestSecuritySupport.staff(fixture.restaurantId(), "MANAGER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenVersion").value(3))
                .andReturn();
        String secondToken = com.jayway.jsonpath.JsonPath.read(
                secondRotation.getResponse().getContentAsString(), "$.tableToken"
        );

        String storedVerifier = jdbcTemplate.queryForObject(
                "SELECT encode(qr_token_hash, 'hex') FROM dining_tables WHERE id = ?",
                String.class,
                fixture.tableId()
        );
        String expectedVerifier = HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(secondToken.getBytes(StandardCharsets.UTF_8))
        );
        org.junit.jupiter.api.Assertions.assertEquals(expectedVerifier, storedVerifier);
        org.junit.jupiter.api.Assertions.assertNotEquals(secondToken, storedVerifier);
        org.junit.jupiter.api.Assertions.assertEquals(0, jdbcTemplate.queryForObject("""
                SELECT count(*) FROM audit_logs
                WHERE table_name = 'dining_tables' AND row_pk = ?
                  AND (COALESCE(jsonb_exists(old_data, 'qr_token_hash'), false)
                       OR COALESCE(jsonb_exists(new_data, 'qr_token_hash'), false))
                """, Integer.class, fixture.tableId().toString()));
        org.junit.jupiter.api.Assertions.assertEquals(2, jdbcTemplate.queryForObject("""
                SELECT count(*) FROM audit_logs
                WHERE table_name = 'dining_tables' AND row_pk = ? AND action = 'UPDATE'
                  AND actor_type = 'STAFF' AND actor_id IS NOT NULL
                """, Integer.class, fixture.tableId().toString()));

        String sessionsPath = "/api/v1/restaurants/%s/tables/%s/sessions"
                .formatted(fixture.restaurantId(), fixture.tableId());
        mockMvc.perform(post(sessionsPath)
                        .header("X-Table-Token", firstToken)
                        .contentType(APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post(sessionsPath)
                        .header("X-Table-Token", secondToken)
                        .contentType(APPLICATION_JSON).content("{}"))
                .andExpect(status().isCreated());
        mockMvc.perform(get(sessionsPath + "/active").header("X-Table-Token", secondToken))
                .andExpect(status().isOk());
    }

    @Test
    @Transactional
    void employeeCannotRotateQrAndManagerFromAnotherRestaurantIsDenied() throws Exception {
        Fixture fixture = createFixture();
        String rotatePath = "/api/v1/restaurants/%s/tables/%s/qr-token/rotate"
                .formatted(fixture.restaurantId(), fixture.tableId());

        mockMvc.perform(post(rotatePath)
                        .with(TestSecuritySupport.staff(fixture.restaurantId(), "EMPLOYEE")))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(rotatePath)
                        .with(TestSecuritySupport.staff(UUID.randomUUID(), "MANAGER")))
                .andExpect(status().isForbidden());
        org.junit.jupiter.api.Assertions.assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT qr_token_version FROM dining_tables WHERE id = ?", Integer.class, fixture.tableId()
        ));
    }

    @Test
    @Transactional
    void managerCanDeactivateAndRestoreTableWithDatabaseTimestamps() throws Exception {
        Fixture fixture = createFixture();
        String base = "/api/v1/restaurants/" + fixture.restaurantId() + "/tables";
        var created = mockMvc.perform(post(base)
                        .with(TestSecuritySupport.staff(fixture.restaurantId(), "MANAGER"))
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"tableNumber":"T2","seats":4,"active":true}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andExpect(jsonPath("$.updatedAt").isNotEmpty())
                .andReturn();
        String tableId = com.jayway.jsonpath.JsonPath.read(created.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(put(base + "/" + tableId)
                        .with(TestSecuritySupport.staff(fixture.restaurantId(), "MANAGER"))
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"tableNumber":"T2","seats":4,"active":false}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.updatedAt").isNotEmpty());
        mockMvc.perform(get(base).with(TestSecuritySupport.staff(fixture.restaurantId(), "MANAGER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[1].active").value(false));
        mockMvc.perform(put(base + "/" + tableId)
                        .with(TestSecuritySupport.staff(fixture.restaurantId(), "MANAGER"))
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"tableNumber":"T2","seats":4,"active":true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));
        org.junit.jupiter.api.Assertions.assertEquals(Boolean.TRUE, jdbcTemplate.queryForObject("""
                SELECT updated_at > created_at FROM dining_tables WHERE id = ?::uuid
                """, Boolean.class, tableId));
    }

    private Fixture createFixture() {
        UUID restaurantId = UUID.randomUUID();
        UUID tableId = UUID.randomUUID();
        jdbcTemplate.update(
                "INSERT INTO restaurants (id, name, country_code, currency_code, default_tax_rate, timezone, fiscal_provider_code) " +
                        "VALUES (?, 'QR test restaurant', 'RW', 'RWF', 0.18, 'Africa/Kigali', 'NONE')",
                restaurantId
        );
        jdbcTemplate.update(
                "INSERT INTO dining_tables (id, restaurant_id, table_number) VALUES (?, ?, 'QR1')",
                tableId,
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
        return new Fixture(restaurantId, tableId);
    }

    private record Fixture(UUID restaurantId, UUID tableId) {
    }
}

