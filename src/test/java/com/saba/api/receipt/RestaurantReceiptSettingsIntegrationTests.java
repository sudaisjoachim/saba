package com.saba.api.receipt;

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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class RestaurantReceiptSettingsIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @Transactional
    void putsAndGetsCountryFlexibleReceiptSettings() throws Exception {
        UUID restaurantId = createRestaurant();
        String request = """
                {
                  "legalName": "Saba Dining Ltd",
                  "displayName": "Saba",
                  "logoUrl": "https://cdn.example.com/brand/logo-v1.webp",
                  "taxIdentifierLabel": "TIN",
                  "taxIdentifier": "1234567890",
                  "addressText": "Kigali, Rwanda",
                  "phone": "+250700000000",
                  "email": "hello@example.com",
                  "website": "https://example.com",
                  "headerText": "Welcome",
                  "footerText": "Murakoze!"
                }
                """;

        mockMvc.perform(put(settingsPath(restaurantId))
                        .with(TestSecuritySupport.staff(restaurantId, "MANAGER"))
                        .contentType(APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.restaurantId").value(restaurantId.toString()))
                .andExpect(jsonPath("$.legalName").value("Saba Dining Ltd"))
                .andExpect(jsonPath("$.taxIdentifierLabel").value("TIN"))
                .andExpect(jsonPath("$.taxIdentifier").value("1234567890"))
                .andExpect(jsonPath("$.logoUrl").value("https://cdn.example.com/brand/logo-v1.webp"))
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andExpect(jsonPath("$.updatedAt").isNotEmpty());

        mockMvc.perform(get(settingsPath(restaurantId))
                        .with(TestSecuritySupport.staff(restaurantId, "MANAGER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.legalName").value("Saba Dining Ltd"))
                .andExpect(jsonPath("$.footerText").value("Murakoze!"));
    }

    @Test
    @Transactional
    void replacesSettingsAndAcceptsOtherCountryIdentifierLabels() throws Exception {
        UUID restaurantId = createRestaurant();
        putSettings(restaurantId, "TIN", "1234567890", "https://cdn.example.com/logo.webp")
                .andExpect(status().isOk());

        putSettings(
                restaurantId,
                "Qualified Invoice Registration Number",
                "T1234567890123",
                "https://cdn.example.com/logo-v2.webp"
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.taxIdentifierLabel").value("Qualified Invoice Registration Number"))
                .andExpect(jsonPath("$.taxIdentifier").value("T1234567890123"))
                .andExpect(jsonPath("$.logoUrl").value("https://cdn.example.com/logo-v2.webp"));

        Integer settingsCount = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM restaurant_receipt_settings WHERE restaurant_id = ?",
                Integer.class,
                restaurantId
        );
        org.junit.jupiter.api.Assertions.assertEquals(1, settingsCount);
    }

    @Test
    @Transactional
    void rejectsHttpLogoUrl() throws Exception {
        UUID restaurantId = createRestaurant();
        String request = """
                {"legalName":"Saba","logoUrl":"http://cdn.example.com/logo.png"}
                """;

        mockMvc.perform(put(settingsPath(restaurantId))
                        .with(TestSecuritySupport.staff(restaurantId, "MANAGER"))
                        .contentType(APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_RECEIPT_SETTINGS"));
    }

    @Test
    @Transactional
    void requiresTaxIdentifierLabelAndValueTogether() throws Exception {
        UUID restaurantId = createRestaurant();
        String request = """
                {"legalName":"Saba","taxIdentifierLabel":"TIN"}
                """;

        mockMvc.perform(put(settingsPath(restaurantId))
                        .with(TestSecuritySupport.staff(restaurantId, "MANAGER"))
                        .contentType(APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_RECEIPT_SETTINGS"));
    }

    @Test
    void getReturnsNotFoundUntilSettingsAreConfigured() throws Exception {
        UUID restaurantId = createRestaurant();

        mockMvc.perform(get(settingsPath(restaurantId))
                        .with(TestSecuritySupport.staff(restaurantId, "MANAGER")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RECEIPT_SETTINGS_NOT_FOUND"));
    }

    private org.springframework.test.web.servlet.ResultActions putSettings(
            UUID restaurantId,
            String taxIdentifierLabel,
            String taxIdentifier,
            String logoUrl
    ) throws Exception {
        String request = """
                {"legalName":"Saba Dining Ltd","logoUrl":"%s","taxIdentifierLabel":"%s","taxIdentifier":"%s"}
                """.formatted(logoUrl, taxIdentifierLabel, taxIdentifier);
        return mockMvc.perform(put(settingsPath(restaurantId))
                .with(TestSecuritySupport.staff(restaurantId, "MANAGER"))
                .contentType(APPLICATION_JSON)
                .content(request));
    }

    private UUID createRestaurant() {
        UUID restaurantId = UUID.randomUUID();
        jdbcTemplate.update(
                "INSERT INTO restaurants (id, name, country_code, currency_code, default_tax_rate, fiscal_provider_code) " +
                        "VALUES (?, 'Receipt test restaurant', 'RW', 'RWF', 0.18, 'NONE')",
                restaurantId
        );
        return restaurantId;
    }

    private String settingsPath(UUID restaurantId) {
        return "/api/v1/restaurants/%s/receipt-settings".formatted(restaurantId);
    }
}

