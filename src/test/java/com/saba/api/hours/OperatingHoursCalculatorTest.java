package com.saba.api.hours;

import com.saba.api.service.hours.OperatingHoursCalculator;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OperatingHoursCalculatorTest {

    private final OperatingHoursCalculator calculator = new OperatingHoursCalculator();

    @Test
    void unconfiguredScheduleIsClosed() {
        var result = calculator.evaluate(LocalDateTime.parse("2026-12-24T03:00:00"), Map.of(), Map.of());

        assertFalse(result.openNow());
        assertEquals("Closed today", result.message());
    }

    @Test
    void openingIntervalIncludesOpeningInstantAndExcludesClosingInstant() {
        var weekly = Map.of(
                DayOfWeek.THURSDAY,
                List.of(new OperatingHoursCalculator.TimeInterval(LocalTime.of(9, 0), LocalTime.of(17, 0)))
        );

        var atOpening = calculator.evaluate(LocalDateTime.parse("2026-12-24T09:00:00"), weekly, Map.of());
        var atClosing = calculator.evaluate(LocalDateTime.parse("2026-12-24T17:00:00"), weekly, Map.of());

        assertTrue(atOpening.openNow());
        assertEquals("Open until 17:00", atOpening.message());
        assertFalse(atClosing.openNow());
    }

    @Test
    void overnightHoursRemainOpenAfterMidnight() {
        var weekly = Map.of(
                DayOfWeek.SUNDAY,
                List.of(new OperatingHoursCalculator.TimeInterval(LocalTime.of(21, 0), LocalTime.of(2, 0)))
        );

        var result = calculator.evaluate(LocalDateTime.parse("2026-12-28T01:30:00"), weekly, Map.of());

        assertTrue(result.openNow());
        assertEquals("Open until 02:00", result.message());
    }

    @Test
    void dateClosureOverridesWeeklyHoursAndIncludesReason() {
        LocalDate date = LocalDate.parse("2026-12-24");
        var weekly = Map.of(
                DayOfWeek.THURSDAY,
                List.of(new OperatingHoursCalculator.TimeInterval(LocalTime.of(9, 0), LocalTime.of(17, 0)))
        );
        var exceptions = Map.of(date,
                new OperatingHoursCalculator.CalendarOverride(true, null, null, "Holiday"));

        var result = calculator.evaluate(date.atTime(12, 0), weekly, exceptions);

        assertFalse(result.openNow());
        assertEquals("Closed today — Holiday", result.message());
    }

    @Test
    void specialHoursReplaceWeeklyHours() {
        LocalDate date = LocalDate.parse("2026-12-24");
        var weekly = Map.of(
                DayOfWeek.THURSDAY,
                List.of(new OperatingHoursCalculator.TimeInterval(LocalTime.of(9, 0), LocalTime.of(17, 0)))
        );
        var exceptions = Map.of(date,
                new OperatingHoursCalculator.CalendarOverride(false, LocalTime.of(10, 0), LocalTime.of(12, 0), "Event"));

        var result = calculator.evaluate(date.atTime(13, 0), weekly, exceptions);

        assertFalse(result.openNow());
        assertEquals("Closed today", result.message());
    }

    @Test
    void activeOvernightAndSpecialIntervalsReportLatestClose() {
        LocalDate today = LocalDate.parse("2026-12-29");
        var weekly = Map.of(
                DayOfWeek.MONDAY,
                List.of(new OperatingHoursCalculator.TimeInterval(LocalTime.of(22, 0), LocalTime.of(2, 0)))
        );
        var exceptions = Map.of(today,
                new OperatingHoursCalculator.CalendarOverride(false, LocalTime.of(1, 0), LocalTime.of(3, 0), "Special"));

        var result = calculator.evaluate(today.atTime(1, 30), weekly, exceptions);

        assertTrue(result.openNow());
        assertEquals("Open until 03:00", result.message());
    }
}

