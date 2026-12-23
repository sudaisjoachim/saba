package com.saba.api.service.hours;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

public class OperatingHoursCalculator {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

    public OpeningStatus evaluate(
            LocalDateTime localNow,
            Map<DayOfWeek, List<TimeInterval>> weeklyHours,
            Map<LocalDate, CalendarOverride> exceptions
    ) {
        LocalDate today = localNow.toLocalDate();
        LocalDateTime latestClose = null;
        for (LocalDate startDate : List.of(today.minusDays(1), today)) {
            for (TimeInterval interval : intervalsFor(startDate, weeklyHours, exceptions)) {
                LocalDate endDate = interval.closeTime().isAfter(interval.openTime())
                        ? startDate
                        : startDate.plusDays(1);
                LocalDateTime opensAt = startDate.atTime(interval.openTime());
                LocalDateTime closesAt = endDate.atTime(interval.closeTime());
                if (!localNow.isBefore(opensAt) && localNow.isBefore(closesAt)
                        && (latestClose == null || closesAt.isAfter(latestClose))) {
                    latestClose = closesAt;
                }
            }
        }
        if (latestClose != null) {
            return new OpeningStatus(true, "Open until " + TIME_FORMAT.format(latestClose.toLocalTime()));
        }

        List<TimeInterval> todayIntervals = intervalsFor(today, weeklyHours, exceptions);
        for (TimeInterval interval : todayIntervals) {
            LocalDateTime opensAt = today.atTime(interval.openTime());
            if (localNow.isBefore(opensAt)) {
                return new OpeningStatus(false, "Opens at " + TIME_FORMAT.format(interval.openTime()));
            }
        }

        CalendarOverride todayOverride = exceptions.get(today);
        if (todayOverride != null && todayOverride.closed()) {
            String reason = todayOverride.reason();
            return new OpeningStatus(false, reason == null || reason.isBlank()
                    ? "Closed today"
                    : "Closed today — " + reason);
        }
        return new OpeningStatus(false, "Closed today");
    }

    private List<TimeInterval> intervalsFor(
            LocalDate date,
            Map<DayOfWeek, List<TimeInterval>> weeklyHours,
            Map<LocalDate, CalendarOverride> exceptions
    ) {
        CalendarOverride override = exceptions.get(date);
        if (override != null) {
            return override.closed()
                    ? List.of()
                    : List.of(new TimeInterval(override.openTime(), override.closeTime()));
        }
        return weeklyHours.getOrDefault(date.getDayOfWeek(), List.of());
    }

    public record TimeInterval(LocalTime openTime, LocalTime closeTime) {
    }

    public record CalendarOverride(boolean closed, LocalTime openTime, LocalTime closeTime, String reason) {
    }

    public record OpeningStatus(boolean openNow, String message) {
    }
}

