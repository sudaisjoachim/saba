package com.saba.api.exception;

public class CalendarExceptionExistsException extends RuntimeException {

    public CalendarExceptionExistsException() {
        super("A calendar exception already exists for that date.");
    }
}

