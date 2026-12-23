package com.saba.api.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record UpdateOperatingHoursRequest(
        @NotNull @Size(max = 56) List<@NotNull @Valid OperatingHoursIntervalRequest> weeklyHours,
        @Size(max = 50) String timezone
) {
}

