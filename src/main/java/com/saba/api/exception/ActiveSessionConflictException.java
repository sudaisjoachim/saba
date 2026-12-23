package com.saba.api.exception;

public class ActiveSessionConflictException extends RuntimeException {

    public ActiveSessionConflictException() {
        super("This table already has an active session.");
    }
}
