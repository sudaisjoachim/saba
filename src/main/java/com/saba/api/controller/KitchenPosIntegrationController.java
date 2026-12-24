package com.saba.api.controller;

import com.saba.api.dto.request.KitchenPosAcknowledgementRequest;
import com.saba.api.dto.response.KitchenPosOutboxResponse;
import com.saba.api.service.integration.KitchenPosOutboxService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
public class KitchenPosIntegrationController {

    private final KitchenPosOutboxService outboxService;

    public KitchenPosIntegrationController(KitchenPosOutboxService outboxService) {
        this.outboxService = outboxService;
    }

    @GetMapping("/api/v1/sessions/{sessionId}/orders/{submissionId}/integration")
    public KitchenPosOutboxResponse getIntegrationStatus(
            @PathVariable UUID sessionId,
            @PathVariable UUID submissionId
    ) {
        return outboxService.getForSubmission(sessionId, submissionId);
    }

    @PostMapping("/api/v1/integrations/kitchen-pos/acknowledgements")
    public KitchenPosOutboxResponse acknowledge(
            @Valid @RequestBody KitchenPosAcknowledgementRequest request,
            @RequestHeader(name = "X-Request-Id", required = false) String requestId
    ) {
        return outboxService.acknowledge(request, requestId);
    }

    @PostMapping("/api/v1/integrations/kitchen-pos/outbox/{outboxId}/retry")
    public KitchenPosOutboxResponse retry(
            @PathVariable UUID outboxId,
            @RequestHeader(name = "X-Request-Id", required = false) String requestId
    ) {
        return outboxService.retry(outboxId, requestId);
    }
}

