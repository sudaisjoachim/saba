package com.saba.api.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.LocalTime;

public record CalendarExceptionRequest(
        @NotNull LocalDate exceptionDate,
        @NotNull Boolean isClosed,
        LocalTime openTime,
        LocalTime closeTime,
        @Size(max = 255) String reason
) {
}

