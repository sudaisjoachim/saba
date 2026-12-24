package com.saba.api.hours;

import com.saba.api.security.TestSecuritySupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class RestaurantHoursIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @Transactional
    void returnsClosedWhenWeeklyScheduleHasNotBeenConfigured() throws Exception {
        UUID restaurantId = createRestaurant();

        mockMvc.perform(get(hoursPath(restaurantId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.scheduleConfigured").value(false))
                .andExpect(jsonPath("$.isOpenNow").value(false))
                .andExpect(jsonPath("$.currentStatus").value("Closed today — Hours not configured"))
                .andExpect(jsonPath("$.weeklyHours.length()").value(0));
    }

    @Test
    @Transactional
    void replacesWeeklyScheduleWithSplitShiftsAndClosedDays() throws Exception {
        UUID restaurantId = createRestaurant();
        String request = weeklyScheduleJson();

        mockMvc.perform(put(hoursPath(restaurantId))
                        .with(TestSecuritySupport.staff(restaurantId, "MANAGER"))
                        .contentType(APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(8))
                .andExpect(jsonPath("$[0].dayOfWeek").value("MONDAY"))
                .andExpect(jsonPath("$[0].isClosed").value(false))
                .andExpect(jsonPath("$[7].dayOfWeek").value("SUNDAY"))
                .andExpect(jsonPath("$[7].isClosed").value(true));

        mockMvc.perform(put(hoursPath(restaurantId))
                        .with(TestSecuritySupport.staff(restaurantId, "MANAGER"))
                        .contentType(APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(8));

        mockMvc.perform(get(hoursPath(restaurantId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.scheduleConfigured").value(true))
                .andExpect(jsonPath("$.timezone").value("Africa/Kigali"))
                .andExpect(jsonPath("$.weeklyHours.length()").value(8));
    }

    @Test
    @Transactional
    void rejectsOverlappingOrIncompleteWeeklyHours() throws Exception {
        UUID restaurantId = createRestaurant();
        String overlapping = """
                {"timezone":"Africa/Kigali","weeklyHours":[
                  {"dayOfWeek":"MONDAY","isClosed":false,"openTime":"09:00:00","closeTime":"15:00:00"},
                  {"dayOfWeek":"MONDAY","isClosed":false,"openTime":"14:00:00","closeTime":"18:00:00"},
                  {"dayOfWeek":"TUESDAY","isClosed":true},
                  {"dayOfWeek":"WEDNESDAY","isClosed":true},
                  {"dayOfWeek":"THURSDAY","isClosed":true},
                  {"dayOfWeek":"FRIDAY","isClosed":true},
                  {"dayOfWeek":"SATURDAY","isClosed":true},
                  {"dayOfWeek":"SUNDAY","isClosed":true}
                ]}
                """;

        mockMvc.perform(put(hoursPath(restaurantId))
                        .with(TestSecuritySupport.staff(restaurantId, "MANAGER"))
                        .contentType(APPLICATION_JSON)
                        .content(overlapping))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_OPERATING_HOURS"));

        mockMvc.perform(put(hoursPath(restaurantId))
                        .with(TestSecuritySupport.staff(restaurantId, "MANAGER"))
                        .contentType(APPLICATION_JSON)
                        .content("{\"weeklyHours\":[]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    @Transactional
    void createsAndDeletesDateException() throws Exception {
        UUID restaurantId = createRestaurant();
        LocalDate exceptionDate = LocalDate.now(ZoneId.of("Asia/Tokyo")).plusDays(2);
        String request = """
                {"exceptionDate":"%s","isClosed":true,"reason":"National Holiday"}
                """.formatted(exceptionDate);

        mockMvc.perform(post(exceptionsPath(restaurantId))
                        .with(TestSecuritySupport.staff(restaurantId, "MANAGER"))
                        .contentType(APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.exceptionDate").value(exceptionDate.toString()))
                .andExpect(jsonPath("$.isClosed").value(true))
                .andExpect(jsonPath("$.reason").value("National Holiday"));

        mockMvc.perform(get(hoursPath(restaurantId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.upcomingExceptions.length()").value(1));

        mockMvc.perform(delete(exceptionsPath(restaurantId) + "/" + exceptionDate)
                        .with(TestSecuritySupport.staff(restaurantId, "MANAGER")))
                .andExpect(status().isNoContent());

        mockMvc.perform(delete(exceptionsPath(restaurantId) + "/" + exceptionDate)
                        .with(TestSecuritySupport.staff(restaurantId, "MANAGER")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CALENDAR_EXCEPTION_NOT_FOUND"));
    }

    @Test
    @Transactional
    void rejectsOverlappingSpecialHoursAndDuplicateDate() throws Exception {
        UUID restaurantId = createRestaurant();
        LocalDate date = LocalDate.now(ZoneId.of("Asia/Tokyo")).plusDays(3);
        String valid = """
                {"exceptionDate":"%s","isClosed":false,"openTime":"10:00:00","closeTime":"18:00:00"}
                """.formatted(date);
        String invalid = """
                {"exceptionDate":"%s","isClosed":false,"openTime":"10:00:00","closeTime":"10:00:00"}
                """.formatted(date);

        mockMvc.perform(post(exceptionsPath(restaurantId))
                        .with(TestSecuritySupport.staff(restaurantId, "MANAGER"))
                        .contentType(APPLICATION_JSON)
                        .content(invalid))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_OPERATING_HOURS"));

        mockMvc.perform(post(exceptionsPath(restaurantId))
                        .with(TestSecuritySupport.staff(restaurantId, "MANAGER"))
                        .contentType(APPLICATION_JSON)
                        .content(valid))
                .andExpect(status().isCreated());
        mockMvc.perform(post(exceptionsPath(restaurantId))
                        .with(TestSecuritySupport.staff(restaurantId, "MANAGER"))
                        .contentType(APPLICATION_JSON)
                        .content(valid))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CALENDAR_EXCEPTION_EXISTS"));
    }

    @Test
    @Transactional
    void returnsNotFoundForUnknownRestaurant() throws Exception {
        mockMvc.perform(get(hoursPath(UUID.randomUUID())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESTAURANT_NOT_FOUND"));
    }

    private String weeklyScheduleJson() {
        return """
                {"weeklyHours":[
                  {"dayOfWeek":"MONDAY","isClosed":false,"openTime":"11:00:00","closeTime":"14:30:00"},
                  {"dayOfWeek":"MONDAY","isClosed":false,"openTime":"17:00:00","closeTime":"22:00:00"},
                  {"dayOfWeek":"TUESDAY","isClosed":false,"openTime":"11:00:00","closeTime":"22:00:00"},
                  {"dayOfWeek":"WEDNESDAY","isClosed":false,"openTime":"11:00:00","closeTime":"22:00:00"},
                  {"dayOfWeek":"THURSDAY","isClosed":false,"openTime":"11:00:00","closeTime":"22:00:00"},
                  {"dayOfWeek":"FRIDAY","isClosed":false,"openTime":"11:00:00","closeTime":"22:00:00"},
                  {"dayOfWeek":"SATURDAY","isClosed":false,"openTime":"11:00:00","closeTime":"22:00:00"},
                  {"dayOfWeek":"SUNDAY","isClosed":true}
                ]}
                """;
    }

    private UUID createRestaurant() {
        UUID restaurantId = UUID.randomUUID();
        jdbcTemplate.update(
                "INSERT INTO restaurants (id, name, country_code, currency_code, default_tax_rate, timezone, fiscal_provider_code) " +
                        "VALUES (?, 'Hours test restaurant', 'RW', 'RWF', 0.18, 'Africa/Kigali', 'NONE')",
                restaurantId
        );
        return restaurantId;
    }

    private String hoursPath(UUID restaurantId) {
        return "/api/v1/restaurants/%s/hours".formatted(restaurantId);
    }

    private String exceptionsPath(UUID restaurantId) {
        return hoursPath(restaurantId) + "/exceptions";
    }
}

