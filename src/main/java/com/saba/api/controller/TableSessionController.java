package com.saba.api.controller;

import com.saba.api.dto.request.OpenTableSessionRequest;
import com.saba.api.dto.response.TableSessionResponse;
import com.saba.api.service.session.TableSessionService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/restaurants/{restaurantId}/tables/{tableId}/sessions")
public class TableSessionController {

    private final TableSessionService tableSessionService;

    public TableSessionController(TableSessionService tableSessionService) {
        this.tableSessionService = tableSessionService;
    }

    @PostMapping
    public ResponseEntity<TableSessionResponse> openSession(
            @PathVariable UUID restaurantId,
            @PathVariable UUID tableId,
            @Valid @RequestBody OpenTableSessionRequest request,
            @RequestHeader(name = "X-Request-Id", required = false) String requestId
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(tableSessionService.openSession(restaurantId, tableId, request, requestId));
    }
}
