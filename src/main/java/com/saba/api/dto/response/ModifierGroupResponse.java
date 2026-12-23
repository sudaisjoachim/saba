package com.saba.api.dto.response;

import tools.jackson.databind.JsonNode;

import java.util.UUID;

public record ModifierGroupResponse(
        UUID id,
        String name,
        int minSelect,
        Integer maxSelect,
        JsonNode options
) {
}
