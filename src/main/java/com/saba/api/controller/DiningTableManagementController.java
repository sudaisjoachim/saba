package com.saba.api.controller;

import com.saba.api.dto.request.UpsertDiningTableRequest;
import com.saba.api.dto.response.DiningTableResponse;
import com.saba.api.service.session.DiningTableManagementService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/restaurants/{restaurantId}/tables")
public class DiningTableManagementController {

    private final DiningTableManagementService diningTableManagementService;

    public DiningTableManagementController(DiningTableManagementService diningTableManagementService) {
        this.diningTableManagementService = diningTableManagementService;
    }

    @GetMapping
    public List<DiningTableResponse> list(@PathVariable UUID restaurantId) {
        return diningTableManagementService.list(restaurantId);
    }

    @PostMapping
    public ResponseEntity<DiningTableResponse> create(
            @PathVariable UUID restaurantId,
            @Valid @RequestBody UpsertDiningTableRequest request,
            @RequestHeader(name = "X-Request-Id", required = false) String requestId
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(diningTableManagementService.create(restaurantId, request, requestId));
    }

    @PutMapping("/{tableId}")
    public DiningTableResponse update(
            @PathVariable UUID restaurantId,
            @PathVariable UUID tableId,
            @Valid @RequestBody UpsertDiningTableRequest request,
            @RequestHeader(name = "X-Request-Id", required = false) String requestId
    ) {
        return diningTableManagementService.update(restaurantId, tableId, request, requestId);
    }
}

