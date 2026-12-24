package com.saba.api.controller;

import com.saba.api.dto.response.IssuedReceiptResponse;
import com.saba.api.service.payment.PaymentService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/receipts")
public class ReceiptController {

    private final PaymentService paymentService;

    public ReceiptController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @GetMapping("/{receiptId}")
    public IssuedReceiptResponse getReceipt(
            @PathVariable UUID receiptId,
            @RequestHeader(name = "X-Table-Token", required = false) String tableToken
    ) {
        return paymentService.getReceiptById(receiptId, tableToken);
    }
}

