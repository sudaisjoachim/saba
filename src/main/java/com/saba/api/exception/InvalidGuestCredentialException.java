package com.saba.api.exception;

public class InvalidGuestCredentialException extends RuntimeException {

    public InvalidGuestCredentialException() {
        super("A valid table QR credential is required for this request.");
    }
}

