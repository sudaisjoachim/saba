package com.saba.api;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@ActiveProfiles("local")
class SabaApiApplicationTests {

    private static final List<String> EXPECTED_TABLES = List.of(
            "restaurants",
            "dining_tables",
            "menu_categories",
            "menu_items",
            "modifier_groups",
            "table_sessions",
            "order_items",
            "payments",
            "audit_logs",
            "restaurant_payment_providers",
            "restaurant_receipt_settings",
            "restaurant_operating_hours",
            "restaurant_calendar_exceptions",
            "fiscal_submissions",
            "issued_receipts"
    );

    @Autowired
    private Flyway flyway;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void contextLoads() {
    }

    @Test
    void flywayMigrationsCreateExpectedTables() {
        assertTrue(
                flyway.info().applied().length >= 7,
                "All initial Flyway migrations must be applied"
        );

        Set<String> createdTables = new HashSet<>(jdbcTemplate.queryForList(
                "SELECT table_name FROM information_schema.tables WHERE table_schema = current_schema()",
                String.class
        ));
        Set<String> missingTables = new HashSet<>(EXPECTED_TABLES);
        missingTables.removeAll(createdTables);

        assertTrue(missingTables.isEmpty(), () -> "Missing migrated tables: " + missingTables);
    }

    @Test
    @Transactional
    void restaurantCanConfigureMultiplePaymentProviders() {
        UUID restaurantId = jdbcTemplate.queryForObject(
                """
                INSERT INTO restaurants (name, country_code, currency_code, default_tax_rate, timezone, fiscal_provider_code)
                VALUES ('Integration Test', 'RW', 'RWF', 0, 'Africa/Kigali', 'RRA_VSDC')
                RETURNING id
                """,
                UUID.class
        );

        jdbcTemplate.update(
                """
                INSERT INTO restaurant_payment_providers (restaurant_id, provider_code)
                VALUES (?, 'MTN_MOMO'), (?, 'AIRTEL_MONEY')
                """,
                restaurantId,
                restaurantId
        );

        Integer providerCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM restaurant_payment_providers WHERE restaurant_id = ? AND is_enabled",
                Integer.class,
                restaurantId
        );

        assertEquals(2, providerCount);
    }
}