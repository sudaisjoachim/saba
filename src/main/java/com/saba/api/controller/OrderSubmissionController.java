package com.saba.api.controller;

import com.saba.api.dto.request.OrderSubmissionRequest;
import com.saba.api.dto.response.OrderSubmissionResponse;
import com.saba.api.service.order.OrderSubmissionService;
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
@RequestMapping("/api/v1/sessions/{sessionId}/orders")
public class OrderSubmissionController {

    private final OrderSubmissionService orderSubmissionService;

    public OrderSubmissionController(OrderSubmissionService orderSubmissionService) {
        this.orderSubmissionService = orderSubmissionService;
    }

    @PostMapping
    public ResponseEntity<OrderSubmissionResponse> submitOrder(
            @PathVariable UUID sessionId,
            @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestHeader(name = "X-Table-Token", required = false) String tableToken,
            @RequestHeader(name = "X-Request-Id", required = false) String requestId,
            @Valid @RequestBody OrderSubmissionRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                orderSubmissionService.submit(sessionId, idempotencyKey, request, tableToken, requestId)
        );
    }
}

