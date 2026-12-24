package com.saba.api.service.integration;

import com.saba.api.audit.AuditContextSetter;
import com.saba.api.domain.entity.KitchenPosOutbox;
import com.saba.api.domain.enums.KitchenPosOutboxStatus;
import com.saba.api.repository.KitchenPosOutboxRepository;
import com.saba.api.repository.OrderItemRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import com.saba.api.domain.enums.OrderItemStatus;
import com.saba.api.domain.entity.OrderItem;

@Component
public class KitchenPosDispatcher {

    private static final int MAX_ATTEMPTS = 8;

    private final KitchenPosOutboxRepository outboxRepository;
    private final AuditContextSetter auditContextSetter;
    private final ObjectMapper objectMapper;
    private final boolean dispatchEnabled;
    private final String baseUrl;
    private final String apiKey;
    private final OrderItemRepository orderItemRepository;

    public KitchenPosDispatcher(
            KitchenPosOutboxRepository outboxRepository,
            AuditContextSetter auditContextSetter,
            ObjectMapper objectMapper,
            OrderItemRepository orderItemRepository,
            @Value("${kitchen-pos.dispatch.enabled:false}") boolean dispatchEnabled,
            @Value("${kitchen-pos.base-url:}") String baseUrl,
            @Value("${kitchen-pos.api-key:}") String apiKey
    ) {
        this.outboxRepository = outboxRepository;
        this.auditContextSetter = auditContextSetter;
        this.objectMapper = objectMapper;
        this.orderItemRepository = orderItemRepository;
        this.dispatchEnabled = dispatchEnabled;
        this.baseUrl = baseUrl;
        this.apiKey = apiKey;
    }

    @Scheduled(fixedDelayString = "${kitchen-pos.dispatch.fixed-delay-ms:30000}")
    public void processDueEvents() {
        if (!dispatchEnabled || baseUrl == null || baseUrl.isBlank()) {
            return;
        }

        Instant now = Instant.now();
        List<KitchenPosOutbox> due = outboxRepository.findDue(
                List.of(KitchenPosOutboxStatus.PENDING, KitchenPosOutboxStatus.RETRYING),
                now
        );
        for (KitchenPosOutbox event : due) {
            if (event.getAttemptCount() >= MAX_ATTEMPTS) {
                event.markFailed("Maximum delivery attempts reached.");
                outboxRepository.save(event);
                continue;
            }
            event.markProcessing(now.plusSeconds(120));
            KitchenPosOutbox claimed = outboxRepository.saveAndFlush(event);
            dispatch(claimed);
        }
    }

    private void dispatch(KitchenPosOutbox event) {
        try {
            byte[] body = objectMapper.writeValueAsBytes(event.getPayload());
            HttpRequest.Builder requestBuilder = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl.replaceAll("/+$", "") + "/orders"))
                    .timeout(Duration.ofSeconds(20))
                    .header("Content-Type", "application/json")
                    .header("Idempotency-Key", event.getIdempotencyKey())
                    .POST(HttpRequest.BodyPublishers.ofByteArray(body));
            if (apiKey != null && !apiKey.isBlank()) {
                requestBuilder.header("Authorization", "Bearer " + apiKey);
            }

            HttpResponse<String> response = HttpClient.newHttpClient().send(
                    requestBuilder.build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                String providerRef = response.headers().firstValue("X-Provider-Ref")
                        .orElse(event.getIdempotencyKey());
                event.acknowledge(providerRef, Instant.now());
                outboxRepository.saveAndFlush(event);
                for (OrderItem item : orderItemRepository.findBySubmissionIdOrderByIdAsc(event.getSubmissionId())) {
                    if (item.getStatus() == OrderItemStatus.PENDING) {
                        item.transitionStatus(OrderItemStatus.SUBMITTED);
                        orderItemRepository.save(item);
                    }
                }
            } else {
                scheduleRetry(event, "Kitchen/POS provider returned HTTP " + response.statusCode());
            }
        } catch (Exception exception) {
            scheduleRetry(event, "Kitchen/POS delivery failed: " + exception.getClass().getSimpleName());
        }
    }

    private void scheduleRetry(KitchenPosOutbox event, String error) {
        int exponent = Math.min(event.getAttemptCount(), 8);
        long delaySeconds = Math.min(900L, 30L * (1L << exponent));
        event.scheduleRetry(error, Instant.now().plusSeconds(delaySeconds));
        outboxRepository.saveAndFlush(event);
    }
}
