package com.saba.api.service.session;

import com.saba.api.dto.response.TableSessionResponse;

public record SessionOpenResult(TableSessionResponse session, boolean created) {
}

