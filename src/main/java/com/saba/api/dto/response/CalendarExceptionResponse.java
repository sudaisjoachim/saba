package com.saba.api.dto.response;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

public record CalendarExceptionResponse(
        UUID id,
        LocalDate exceptionDate,
        boolean isClosed,
        LocalTime openTime,
        LocalTime closeTime,
        String reason
) {
}

