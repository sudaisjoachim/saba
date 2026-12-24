package com.saba.api.controller;

import com.saba.api.dto.response.SessionPaymentHistoryResponse;
import com.saba.api.service.payment.PaymentHistoryService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/restaurants/{restaurantId}/sessions/{sessionId}")
public class RestaurantPaymentHistoryController {

    private final PaymentHistoryService paymentHistoryService;

    public RestaurantPaymentHistoryController(PaymentHistoryService paymentHistoryService) {
        this.paymentHistoryService = paymentHistoryService;
    }

    @GetMapping("/payments")
    public SessionPaymentHistoryResponse getPayments(@PathVariable UUID restaurantId, @PathVariable UUID sessionId) {
        return paymentHistoryService.getHistory(restaurantId, sessionId);
    }
}

