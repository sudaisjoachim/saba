package com.saba.api.controller;

import com.saba.api.dto.request.UpdateReceiptSettingsRequest;
import com.saba.api.dto.response.ReceiptSettingsResponse;
import com.saba.api.service.receipt.ReceiptSettingsService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/restaurants/{restaurantId}/receipt-settings")
public class RestaurantReceiptSettingsController {

    private final ReceiptSettingsService receiptSettingsService;

    public RestaurantReceiptSettingsController(ReceiptSettingsService receiptSettingsService) {
        this.receiptSettingsService = receiptSettingsService;
    }

    @GetMapping
    public ReceiptSettingsResponse getSettings(@PathVariable UUID restaurantId) {
        return receiptSettingsService.getSettings(restaurantId);
    }

    @PutMapping
    public ReceiptSettingsResponse putSettings(
            @PathVariable UUID restaurantId,
            @Valid @RequestBody UpdateReceiptSettingsRequest request
    ) {
        return receiptSettingsService.putSettings(restaurantId, request);
    }
}

