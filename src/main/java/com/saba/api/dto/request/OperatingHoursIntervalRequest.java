package com.saba.api.dto.request;

import jakarta.validation.constraints.NotNull;

import java.time.DayOfWeek;
import java.time.LocalTime;

public record OperatingHoursIntervalRequest(
        @NotNull DayOfWeek dayOfWeek,
        @NotNull Boolean isClosed,
        LocalTime openTime,
        LocalTime closeTime
) {
}

