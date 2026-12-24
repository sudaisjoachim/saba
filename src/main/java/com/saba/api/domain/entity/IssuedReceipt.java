package com.saba.api.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "issued_receipts")
public class IssuedReceipt {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "session_id", nullable = false)
    private UUID sessionId;

    @Column(name = "payment_id", nullable = false)
    private UUID paymentId;

    @Column(name = "restaurant_id", nullable = false)
    private UUID restaurantId;

    @Column(name = "receipt_number", nullable = false, length = 64)
    private String receiptNumber;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private JsonNode snapshot;

    @Column(name = "issued_at", nullable = false)
    private Instant issuedAt;

    protected IssuedReceipt() {
    }

    public IssuedReceipt(UUID sessionId, UUID paymentId, UUID restaurantId, String receiptNumber, JsonNode snapshot, Instant issuedAt) {
        this.sessionId = sessionId;
        this.paymentId = paymentId;
        this.restaurantId = restaurantId;
        this.receiptNumber = receiptNumber;
        this.snapshot = snapshot;
        this.issuedAt = issuedAt;
    }

    public UUID getId() { return id; }
    public UUID getSessionId() { return sessionId; }
    public UUID getPaymentId() { return paymentId; }
    public UUID getRestaurantId() { return restaurantId; }
    public String getReceiptNumber() { return receiptNumber; }
    public JsonNode getSnapshot() { return snapshot; }
    public Instant getIssuedAt() { return issuedAt; }
}

