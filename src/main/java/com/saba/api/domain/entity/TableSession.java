package com.saba.api.domain.entity;

import com.saba.api.domain.enums.SessionStatus;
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
@Table(name = "table_sessions")
public class TableSession {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "restaurant_id", nullable = false)
    private UUID restaurantId;

    @Column(name = "table_id", nullable = false)
    private UUID tableId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SessionStatus status;

    @Column(name = "guest_count")
    private Integer guestCount;

    @Column(name = "tax_rate", nullable = false, precision = 5, scale = 4)
    private BigDecimal taxRate;

    @Column(name = "opened_at", nullable = false)
    private Instant openedAt;

    protected TableSession() {
    }

    public TableSession(UUID restaurantId, UUID tableId, Integer guestCount, BigDecimal taxRate, Instant openedAt) {
        this.restaurantId = restaurantId;
        this.tableId = tableId;
        this.guestCount = guestCount;
        this.taxRate = taxRate;
        this.openedAt = openedAt;
        this.status = SessionStatus.OPEN;
    }

    public UUID getId() {
        return id;
    }

    public UUID getRestaurantId() {
        return restaurantId;
    }

    public UUID getTableId() {
        return tableId;
    }

    public SessionStatus getStatus() {
        return status;
    }

    public Integer getGuestCount() {
        return guestCount;
    }

    public BigDecimal getTaxRate() {
        return taxRate;
    }

    public Instant getOpenedAt() {
        return openedAt;
    }

    public void markBilled() {
        this.status = com.saba.api.domain.enums.SessionStatus.BILLED;
    }

    public void markPaid() {
        this.status = com.saba.api.domain.enums.SessionStatus.PAID;
    }
}