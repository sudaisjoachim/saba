package com.saba.api.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.UUID;

@Entity
@Table(name = "restaurant_operating_hours")
public class RestaurantOperatingHours {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "restaurant_id", nullable = false)
    private UUID restaurantId;

    @Column(name = "day_of_week", nullable = false)
    private short dayOfWeek;

    @Column(name = "is_closed", nullable = false)
    private boolean closed;

    @Column(name = "open_time")
    private LocalTime openTime;

    @Column(name = "close_time")
    private LocalTime closeTime;

    protected RestaurantOperatingHours() {
    }

    public RestaurantOperatingHours(
            UUID restaurantId,
            DayOfWeek dayOfWeek,
            boolean closed,
            LocalTime openTime,
            LocalTime closeTime
    ) {
        this.restaurantId = restaurantId;
        this.dayOfWeek = (short) dayOfWeek.getValue();
        this.closed = closed;
        this.openTime = openTime;
        this.closeTime = closeTime;
    }

    public UUID getId() { return id; }
    public UUID getRestaurantId() { return restaurantId; }
    public DayOfWeek getDayOfWeek() { return DayOfWeek.of(dayOfWeek); }
    public boolean isClosed() { return closed; }
    public LocalTime getOpenTime() { return openTime; }
    public LocalTime getCloseTime() { return closeTime; }
}

