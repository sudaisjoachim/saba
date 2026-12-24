package com.saba.api.controller;

import com.saba.api.dto.response.OrderSubmissionResponse;
import com.saba.api.service.order.RestaurantOrderQueueService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/restaurants/{restaurantId}/orders")
public class RestaurantOrderQueueController {

    private final RestaurantOrderQueueService restaurantOrderQueueService;

    public RestaurantOrderQueueController(RestaurantOrderQueueService restaurantOrderQueueService) {
        this.restaurantOrderQueueService = restaurantOrderQueueService;
    }

    @GetMapping
    public Page<OrderSubmissionResponse> queue(
            @PathVariable UUID restaurantId,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return restaurantOrderQueueService.queue(restaurantId, pageable);
    }
}

