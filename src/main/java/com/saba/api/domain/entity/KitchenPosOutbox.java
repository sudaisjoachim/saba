package com.saba.api.domain.entity;

import com.saba.api.domain.enums.KitchenPosOutboxStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.generator.EventType;
import org.hibernate.type.SqlTypes;
import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "kitchen_pos_outbox")
public class KitchenPosOutbox {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "restaurant_id", nullable = false)
    private UUID restaurantId;

    @Column(name = "session_id", nullable = false)
    private UUID sessionId;

    @Column(name = "submission_id", nullable = false)
    private UUID submissionId;

    @Column(name = "event_type", nullable = false, length = 40)
    private String eventType;

    @Column(name = "idempotency_key", nullable = false, length = 128)
    private String idempotencyKey;

    @Column(name = "provider_code", length = 30)
    private String providerCode;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private JsonNode payload;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private KitchenPosOutboxStatus status;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @Column(name = "provider_ref", columnDefinition = "text")
    private String providerRef;

    @Column(name = "last_error", columnDefinition = "text")
    private String lastError;

    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt;

    @Column(name = "claimed_until")
    private Instant claimedUntil;

    @Column(name = "acknowledged_at")
    private Instant acknowledgedAt;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @Generated(event = {EventType.INSERT, EventType.UPDATE})
    @Column(name = "updated_at", insertable = false, updatable = false)
    private Instant updatedAt;

    protected KitchenPosOutbox() {
    }

    public KitchenPosOutbox(
            UUID restaurantId,
            UUID sessionId,
            UUID submissionId,
            String idempotencyKey,
            String providerCode,
            JsonNode payload,
            Instant nextAttemptAt
    ) {
        this.restaurantId = restaurantId;
        this.sessionId = sessionId;
        this.submissionId = submissionId;
        this.eventType = "ORDER_SUBMITTED";
        this.idempotencyKey = idempotencyKey;
        this.providerCode = providerCode;
        this.payload = payload;
        this.status = KitchenPosOutboxStatus.PENDING;
        this.attemptCount = 0;
        this.nextAttemptAt = nextAttemptAt;
    }

    public UUID getId() { return id; }
    public UUID getRestaurantId() { return restaurantId; }
    public UUID getSessionId() { return sessionId; }
    public UUID getSubmissionId() { return submissionId; }
    public String getEventType() { return eventType; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getProviderCode() { return providerCode; }
    public JsonNode getPayload() { return payload; }
    public KitchenPosOutboxStatus getStatus() { return status; }
    public int getAttemptCount() { return attemptCount; }
    public String getProviderRef() { return providerRef; }
    public String getLastError() { return lastError; }
    public Instant getNextAttemptAt() { return nextAttemptAt; }
    public Instant getAcknowledgedAt() { return acknowledgedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public void acknowledge(String providerRef, Instant acknowledgedAt) {
        this.status = KitchenPosOutboxStatus.ACKNOWLEDGED;
        this.providerRef = providerRef;
        this.acknowledgedAt = acknowledgedAt;
        this.claimedUntil = null;
        this.lastError = null;
    }

    public void markProcessing(Instant claimUntil) {
        this.status = KitchenPosOutboxStatus.PROCESSING;
        this.claimedUntil = claimUntil;
        this.attemptCount += 1;
    }

    public void scheduleRetry(String error, Instant nextAttemptAt) {
        this.status = KitchenPosOutboxStatus.RETRYING;
        this.lastError = error;
        this.nextAttemptAt = nextAttemptAt;
        this.claimedUntil = null;
    }

    public void markFailed(String error) {
        this.status = KitchenPosOutboxStatus.FAILED;
        this.lastError = error;
        this.claimedUntil = null;
    }

    public void resetForRetry(Instant nextAttemptAt) {
        this.status = KitchenPosOutboxStatus.RETRYING;
        this.attemptCount = 0;
        this.lastError = null;
        this.nextAttemptAt = nextAttemptAt;
        this.claimedUntil = null;
        this.providerRef = null;
        this.acknowledgedAt = null;
    }
}
