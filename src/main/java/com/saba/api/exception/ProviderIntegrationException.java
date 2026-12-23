package com.saba.api.exception;

public class ProviderIntegrationException extends RuntimeException {

    private final String providerCode;

    public ProviderIntegrationException(String providerCode, String message, Throwable cause) {
        super(message, cause);
        this.providerCode = providerCode;
    }

    public String getProviderCode() {
        return providerCode;
    }
}
