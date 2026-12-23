package com.saba.api.exception;

public class RestaurantClosedException extends RuntimeException {

    public RestaurantClosedException(String message) {
        super(message);
    }
}

