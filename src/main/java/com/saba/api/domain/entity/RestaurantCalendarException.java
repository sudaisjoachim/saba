package com.saba.api.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

@Entity
@Table(name = "restaurant_calendar_exceptions")
public class RestaurantCalendarException {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "restaurant_id", nullable = false)
    private UUID restaurantId;

    @Column(name = "exception_date", nullable = false)
    private LocalDate exceptionDate;

    @Column(name = "is_closed", nullable = false)
    private boolean closed;

    @Column(name = "open_time")
    private LocalTime openTime;

    @Column(name = "close_time")
    private LocalTime closeTime;

    @Column(length = 255)
    private String reason;

    protected RestaurantCalendarException() {
    }

    public RestaurantCalendarException(
            UUID restaurantId,
            LocalDate exceptionDate,
            boolean closed,
            LocalTime openTime,
            LocalTime closeTime,
            String reason
    ) {
        this.restaurantId = restaurantId;
        this.exceptionDate = exceptionDate;
        this.closed = closed;
        this.openTime = openTime;
        this.closeTime = closeTime;
        this.reason = reason;
    }

    public UUID getId() { return id; }
    public UUID getRestaurantId() { return restaurantId; }
    public LocalDate getExceptionDate() { return exceptionDate; }
    public boolean isClosed() { return closed; }
    public LocalTime getOpenTime() { return openTime; }
    public LocalTime getCloseTime() { return closeTime; }
    public String getReason() { return reason; }
}

