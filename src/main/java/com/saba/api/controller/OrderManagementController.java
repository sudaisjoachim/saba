package com.saba.api.controller;

import com.saba.api.dto.request.UpdateOrderItemStatusRequest;
import com.saba.api.dto.response.OrderItemResponse;
import com.saba.api.dto.response.OrderSubmissionResponse;
import com.saba.api.service.order.OrderManagementService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/sessions/{sessionId}/orders")
public class OrderManagementController {

    private final OrderManagementService orderManagementService;

    public OrderManagementController(OrderManagementService orderManagementService) {
        this.orderManagementService = orderManagementService;
    }

    @GetMapping
    public Page<OrderSubmissionResponse> getOrders(
            @PathVariable UUID sessionId,
            @RequestHeader(name = "X-Table-Token", required = false) String tableToken,
            @PageableDefault(size = 20, sort = "roundNumber", direction = Sort.Direction.DESC)
            Pageable pageable
    ) {
        return orderManagementService.getOrders(sessionId, tableToken, pageable);
    }

    @PatchMapping("/{submissionId}/items/{itemId}/status")
    public OrderItemResponse updateStatus(
            @PathVariable UUID sessionId,
            @PathVariable UUID submissionId,
            @PathVariable Long itemId,
            @Valid @RequestBody UpdateOrderItemStatusRequest request,
            @RequestHeader(name = "X-Request-Id", required = false) String requestId
    ) {
        return orderManagementService.updateStatus(
                sessionId,
                submissionId,
                itemId,
                request.status(),
                requestId
        );
    }

    @PostMapping("/{submissionId}/items/{itemId}/cancel")
    public OrderItemResponse cancel(
            @PathVariable UUID sessionId,
            @PathVariable UUID submissionId,
            @PathVariable Long itemId,
            @RequestHeader(name = "X-Request-Id", required = false) String requestId
    ) {
        return orderManagementService.cancel(sessionId, submissionId, itemId, requestId);
    }
}

