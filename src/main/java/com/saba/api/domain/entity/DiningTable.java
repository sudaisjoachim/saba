package com.saba.api.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "dining_tables")
public class DiningTable {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "restaurant_id", nullable = false)
    private UUID restaurantId;

    @Column(name = "is_active", nullable = false)
    private boolean active;

    @Column(name = "qr_token_version", nullable = false)
    private int qrTokenVersion;

    @Column(name = "qr_token_hash")
    private byte[] qrTokenHash;

    @Column(name = "table_number", nullable = false, length = 20)
    private String tableNumber;

    @Column(nullable = false)
    private int seats;

    @Generated(event = EventType.INSERT)
    @Column(name = "created_at", insertable = false, updatable = false)
    private Instant createdAt;

    @Generated(event = {EventType.INSERT, EventType.UPDATE})
    @Column(name = "updated_at", insertable = false, updatable = false)
    private Instant updatedAt;

    protected DiningTable() {
    }

    public DiningTable(UUID restaurantId, String tableNumber, int seats) {
        this.restaurantId = restaurantId;
        this.tableNumber = tableNumber;
        this.seats = seats;
        this.active = true;
        this.qrTokenVersion = 1;
    }

    public UUID getId() {
        return id;
    }

    public UUID getRestaurantId() {
        return restaurantId;
    }

    public boolean isActive() {
        return active;
    }

    public int getQrTokenVersion() {
        return qrTokenVersion;
    }

    public byte[] getQrTokenHash() {
        return qrTokenHash == null ? null : qrTokenHash.clone();
    }

    public String getTableNumber() {
        return tableNumber;
    }

    public int getSeats() {
        return seats;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void rotateQrToken(byte[] tokenHash) {
        if (tokenHash == null || tokenHash.length != 32) {
            throw new IllegalArgumentException("A table QR token verifier must be 32 bytes.");
        }
        this.qrTokenVersion = Math.addExact(qrTokenVersion, 1);
        this.qrTokenHash = tokenHash.clone();
    }

    public void update(String tableNumber, int seats, boolean active) {
        this.tableNumber = tableNumber;
        this.seats = seats;
        this.active = active;
    }
}