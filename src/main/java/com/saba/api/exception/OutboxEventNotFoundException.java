package com.saba.api.exception;

public class OutboxEventNotFoundException extends RuntimeException {

    public OutboxEventNotFoundException() {
        super("Kitchen/POS outbox event was not found.");
    }
}

