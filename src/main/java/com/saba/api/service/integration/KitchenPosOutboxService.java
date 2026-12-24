package com.saba.api.service.integration;

import com.saba.api.audit.AuditContextSetter;
import com.saba.api.domain.entity.KitchenPosOutbox;
import com.saba.api.domain.entity.OrderItem;
import com.saba.api.domain.enums.KitchenPosOutboxStatus;
import com.saba.api.dto.request.KitchenPosAcknowledgementRequest;
import com.saba.api.dto.response.KitchenPosOutboxResponse;
import com.saba.api.exception.DuplicateRequestException;
import com.saba.api.exception.InvalidStateTransitionException;
import com.saba.api.exception.OutboxEventNotFoundException;
import com.saba.api.repository.KitchenPosOutboxRepository;
import com.saba.api.repository.OrderItemRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class KitchenPosOutboxService {

    private final KitchenPosOutboxRepository outboxRepository;
    private final OrderItemRepository orderItemRepository;
    private final AuditContextSetter auditContextSetter;

    public KitchenPosOutboxService(
            KitchenPosOutboxRepository outboxRepository,
            OrderItemRepository orderItemRepository,
            AuditContextSetter auditContextSetter
    ) {
        this.outboxRepository = outboxRepository;
        this.orderItemRepository = orderItemRepository;
        this.auditContextSetter = auditContextSetter;
    }

    @Transactional(readOnly = true)
    public KitchenPosOutboxResponse getForSubmission(UUID sessionId, UUID submissionId) {
        KitchenPosOutbox event = outboxRepository.findBySessionIdAndSubmissionId(sessionId, submissionId)
                .orElseThrow(OutboxEventNotFoundException::new);
        return toResponse(event);
    }

    @Transactional
    public KitchenPosOutboxResponse acknowledge(
            KitchenPosAcknowledgementRequest request,
            String requestId
    ) {
        if (request.status() != null && !"ACKNOWLEDGED".equalsIgnoreCase(request.status().trim())) {
            throw new InvalidStateTransitionException("Only ACKNOWLEDGED acknowledgements are accepted.");
        }

        KitchenPosOutbox event = outboxRepository.findById(request.outboxId())
                .orElseThrow(OutboxEventNotFoundException::new);

        if (event.getStatus() == KitchenPosOutboxStatus.ACKNOWLEDGED) {
            if (event.getProviderRef() != null
                    && !event.getProviderRef().equals(request.providerReference())) {
                throw new DuplicateRequestException("This acknowledgement conflicts with an existing provider reference.");
            }
            return toResponse(event);
        }

        auditContextSetter.setActor("SYSTEM", null, requestId);
        event.acknowledge(request.providerReference().trim(), request.acknowledgedAt());
        outboxRepository.saveAndFlush(event);

        for (OrderItem item : orderItemRepository.findBySubmissionIdOrderByIdAsc(event.getSubmissionId())) {
            if (item.getStatus().name().equals("PENDING")) {
                item.transitionStatus(com.saba.api.domain.enums.OrderItemStatus.SUBMITTED);
                orderItemRepository.save(item);
            }
        }
        return toResponse(event);
    }

    @Transactional
    public KitchenPosOutboxResponse retry(UUID outboxId, String requestId) {
        KitchenPosOutbox event = outboxRepository.findById(outboxId)
                .orElseThrow(OutboxEventNotFoundException::new);
        if (event.getStatus() == KitchenPosOutboxStatus.ACKNOWLEDGED) {
            return toResponse(event);
        }
        auditContextSetter.setActor("STAFF", null, requestId);
        event.resetForRetry(Instant.now().plusSeconds(30));
        outboxRepository.saveAndFlush(event);
        return toResponse(event);
    }

    private KitchenPosOutboxResponse toResponse(KitchenPosOutbox event) {
        return new KitchenPosOutboxResponse(
                event.getId(),
                event.getSessionId(),
                event.getSubmissionId(),
                event.getEventType(),
                event.getStatus().name(),
                event.getAttemptCount(),
                event.getProviderRef(),
                event.getNextAttemptAt(),
                event.getAcknowledgedAt()
        );
    }
}

