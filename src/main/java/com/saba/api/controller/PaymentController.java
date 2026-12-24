package com.saba.api.controller;

import com.saba.api.dto.request.CreatePaymentRequest;
import com.saba.api.dto.response.IssuedReceiptResponse;
import com.saba.api.dto.response.PaymentResponse;
import com.saba.api.service.payment.PaymentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/sessions/{sessionId}")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping("/payments")
    public ResponseEntity<PaymentResponse> createPayment(
            @PathVariable UUID sessionId,
            @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestHeader(name = "X-Request-Id", required = false) String requestId,
            @Valid @RequestBody CreatePaymentRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                paymentService.createPayment(sessionId, idempotencyKey, request, requestId)
        );
    }

    @GetMapping("/receipt")
    public IssuedReceiptResponse getReceiptBySession(
            @PathVariable UUID sessionId,
            @RequestHeader(name = "X-Table-Token", required = false) String tableToken
    ) {
        return paymentService.getReceiptBySession(sessionId, tableToken);
    }
}


