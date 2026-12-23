package com.saba.api.dto.response;

import java.util.List;
import java.util.UUID;

public record RestaurantHoursResponse(
        UUID restaurantId,
        String timezone,
        boolean scheduleConfigured,
        boolean isOpenNow,
        String currentStatus,
        List<OperatingHoursIntervalResponse> weeklyHours,
        List<CalendarExceptionResponse> upcomingExceptions
) {
}

