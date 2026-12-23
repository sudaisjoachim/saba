package com.saba.api.dto.response;

import java.time.DayOfWeek;
import java.time.LocalTime;

public record OperatingHoursIntervalResponse(
        DayOfWeek dayOfWeek,
        boolean isClosed,
        LocalTime openTime,
        LocalTime closeTime
) {
}

