package com.saba.api.dto.response;

import java.util.List;

public record SessionPaymentHistoryResponse(
        CheckoutSummaryResponse checkout,
        List<PaymentResponse> payments
) {
}

