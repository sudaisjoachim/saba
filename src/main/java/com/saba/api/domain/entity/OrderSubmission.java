package com.saba.api.domain.entity;

import com.saba.api.domain.enums.OrderSourceClient;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "order_submissions")
public class OrderSubmission {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "session_id", nullable = false)
    private UUID sessionId;

    @Column(name = "round_number", nullable = false)
    private int roundNumber;

    @Column(name = "idempotency_key", nullable = false, length = 128)
    private String idempotencyKey;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "request_hash", nullable = false, length = 64)
    private String requestHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_client", nullable = false, length = 20)
    private OrderSourceClient sourceClient;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "currency_code", nullable = false, length = 3)
    private String currencyCode;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal subtotal;

    @Column(name = "tax_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal taxAmount;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal total;

    protected OrderSubmission() {
    }

    public OrderSubmission(
            UUID sessionId,
            int roundNumber,
            String idempotencyKey,
            String requestHash,
            OrderSourceClient sourceClient,
            String currencyCode,
            BigDecimal subtotal,
            BigDecimal taxAmount,
            BigDecimal total
    ) {
        this.sessionId = sessionId;
        this.roundNumber = roundNumber;
        this.idempotencyKey = idempotencyKey;
        this.requestHash = requestHash;
        this.sourceClient = sourceClient;
        this.currencyCode = currencyCode;
        this.subtotal = subtotal;
        this.taxAmount = taxAmount;
        this.total = total;
    }

    public UUID getId() {
        return id;
    }

    public UUID getSessionId() {
        return sessionId;
    }

    public int getRoundNumber() {
        return roundNumber;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public String getRequestHash() {
        return requestHash;
    }

    public OrderSourceClient getSourceClient() {
        return sourceClient;
    }

    public String getCurrencyCode() {
        return currencyCode;
    }

    public BigDecimal getSubtotal() {
        return subtotal;
    }

    public BigDecimal getTaxAmount() {
        return taxAmount;
    }

    public BigDecimal getTotal() {
        return total;
    }
}
