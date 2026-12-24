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

import java.time.DayOfWeek;
import java.util.UUID;

import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class TableSessionControllerIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @Transactional
    void opensSessionAndSnapshotsRestaurantTaxRate() throws Exception {
        TestTable table = createTable(true);

        mockMvc.perform(post(sessionPath(table))
                        .header("X-Table-Token", table.tableToken())
                        .contentType(APPLICATION_JSON)
                        .header("X-Request-Id", "session-open-test")
                        .content("{\"guestCount\":3}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.restaurantId").value(table.restaurantId().toString()))
                .andExpect(jsonPath("$.tableId").value(table.tableId().toString()))
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.guestCount").value(3))
                .andExpect(jsonPath("$.taxRate").value(0.18))
                .andExpect(jsonPath("$.openedAt").isNotEmpty());
    }

    @Test
    @Transactional
    void rejectsSecondActiveSessionForSameTable() throws Exception {
        TestTable table = createTable(true);
        String path = sessionPath(table);

        var first = mockMvc.perform(post(path)
                        .header("X-Table-Token", table.tableToken())
                        .contentType(APPLICATION_JSON).content("{}"))
                .andExpect(status().isCreated())
                .andReturn();
        String sessionId = com.jayway.jsonpath.JsonPath.read(
                first.getResponse().getContentAsString(), "$.id"
        );

        mockMvc.perform(post(path)
                        .header("X-Table-Token", table.tableToken())
                        .contentType(APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(sessionId));
    }

    @Test
    @Transactional
    void requiresTableTokenAndSupportsActiveSessionLookup() throws Exception {
        TestTable table = createTable(true);
        String activePath = sessionPath(table) + "/active";

        mockMvc.perform(post(sessionPath(table)).contentType(APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_GUEST_CREDENTIAL"));
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(activePath)
                        .header("X-Table-Token", table.tableToken()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SESSION_NOT_FOUND"));

        var opened = mockMvc.perform(post(sessionPath(table))
                        .header("X-Table-Token", table.tableToken())
                        .contentType(APPLICATION_JSON).content("{}"))
                .andExpect(status().isCreated())
                .andReturn();
        String sessionId = com.jayway.jsonpath.JsonPath.read(opened.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(activePath)
                        .header("X-Table-Token", table.tableToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(sessionId));
    }

    @Test
    @Transactional
    void rejectsInactiveTableAsNotFound() throws Exception {
        TestTable table = createTable(false);

        mockMvc.perform(post(sessionPath(table))
                        .header("X-Table-Token", table.tableToken())
                        .contentType(APPLICATION_JSON).content("{}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("TABLE_NOT_FOUND"));
    }

    @Test
    void rejectsUnknownTable() throws Exception {
        TestTable table = createRestaurantOnly();

        mockMvc.perform(post(sessionPath(table)).contentType(APPLICATION_JSON).content("{}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("TABLE_NOT_FOUND"));
    }

    @Test
    @Transactional
    void validatesGuestCountAsPositive() throws Exception {
        TestTable table = createTable(true);

        mockMvc.perform(post(sessionPath(table))
                        .header("X-Table-Token", table.tableToken())
                        .contentType(APPLICATION_JSON)
                        .content("{\"guestCount\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details[0]").value("guestCount: must be at least 1"));
    }

    @Test
    @Transactional
    void blocksOpeningSessionWhenRestaurantHasNoHoursConfigured() throws Exception {
        TestTable table = createRestaurantOnly();
        jdbcTemplate.update(
                "INSERT INTO dining_tables (id, restaurant_id, table_number) VALUES (?, ?, 'T1')",
                table.tableId(),
                table.restaurantId()
        );

        String tableToken = TestSecuritySupport.provisionTableToken(jdbcTemplate, table.tableId());
        mockMvc.perform(post(sessionPath(table))
                        .header("X-Table-Token", tableToken)
                        .contentType(APPLICATION_JSON).content("{}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RESTAURANT_CLOSED"));

        Integer sessionCount = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM table_sessions WHERE table_id = ?",
                Integer.class,
                table.tableId()
        );
        org.junit.jupiter.api.Assertions.assertEquals(0, sessionCount);
    }

    private TestTable createTable(boolean active) {
        TestTable table = createRestaurantOnly();
        jdbcTemplate.update(
                "INSERT INTO dining_tables (id, restaurant_id, table_number, is_active) VALUES (?, ?, 'T1', ?)",
                table.tableId(),
                table.restaurantId(),
                active
        );
        String token = active ? TestSecuritySupport.provisionTableToken(jdbcTemplate, table.tableId()) : null;
        for (DayOfWeek day : DayOfWeek.values()) {
            jdbcTemplate.update(
                    "INSERT INTO restaurant_operating_hours " +
                            "(restaurant_id, day_of_week, is_closed, open_time, close_time) " +
                            "VALUES (?, ?, FALSE, '00:00', '23:59:59')",
                    table.restaurantId(),
                    day.getValue()
            );
        }
        return new TestTable(table.restaurantId(), table.tableId(), token);
    }

    private TestTable createRestaurantOnly() {
        UUID restaurantId = UUID.randomUUID();
        UUID tableId = UUID.randomUUID();
        jdbcTemplate.update(
                """
                INSERT INTO restaurants
                    (id, name, country_code, currency_code, default_tax_rate, timezone, fiscal_provider_code)
                VALUES (?, 'Session test restaurant', 'RW', 'RWF', 0.1800, 'Africa/Kigali', 'RRA_VSDC')
                """,
                restaurantId
        );
        return new TestTable(restaurantId, tableId, null);
    }

    private String sessionPath(TestTable table) {
        return "/api/v1/restaurants/%s/tables/%s/sessions".formatted(
                table.restaurantId(),
                table.tableId()
        );
    }

    private record TestTable(UUID restaurantId, UUID tableId, String tableToken) {
    }
}
