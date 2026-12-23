package com.saba.api.dto.request;

import com.saba.api.domain.enums.OrderSourceClient;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record OrderSubmissionRequest(
        @NotNull OrderSourceClient sourceClient,
        @NotEmpty @Size(max = 50) List<@NotNull @Valid OrderLineRequest> items
) {
}
