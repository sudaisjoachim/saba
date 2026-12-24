package com.saba.api.domain.entity;

import com.saba.api.domain.enums.PaymentMethod;
import com.saba.api.domain.enums.PaymentStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "payments")
public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "session_id", nullable = false)
    private UUID sessionId;

    @Column(name = "restaurant_id", nullable = false)
    private UUID restaurantId;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentMethod method;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentStatus status;

    @Column(name = "idempotency_key", nullable = false, length = 64)
    private String idempotencyKey;

    @Column(name = "external_ref", columnDefinition = "text")
    private String externalRef;

    @Column(name = "provider_code", length = 30)
    private String providerCode;

    @Column(name = "paid_at")
    private Instant paidAt;

    protected Payment() {
    }

    public Payment(
            UUID sessionId,
            UUID restaurantId,
            BigDecimal amount,
            PaymentMethod method,
            String idempotencyKey,
            String externalRef,
            String providerCode,
            Instant paidAt
    ) {
        this.sessionId = sessionId;
        this.restaurantId = restaurantId;
        this.amount = amount;
        this.method = method;
        this.status = PaymentStatus.COMPLETED;
        this.idempotencyKey = idempotencyKey;
        this.externalRef = externalRef;
        this.providerCode = providerCode;
        this.paidAt = paidAt;
    }

    public UUID getId() { return id; }
    public UUID getSessionId() { return sessionId; }
    public UUID getRestaurantId() { return restaurantId; }
    public BigDecimal getAmount() { return amount; }
    public PaymentMethod getMethod() { return method; }
    public PaymentStatus getStatus() { return status; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getExternalRef() { return externalRef; }
    public String getProviderCode() { return providerCode; }
    public Instant getPaidAt() { return paidAt; }
}

