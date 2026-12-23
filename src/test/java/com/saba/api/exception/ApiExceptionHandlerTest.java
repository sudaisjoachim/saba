package com.saba.api.exception;

import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ApiExceptionHandlerTest {

    private final ApiExceptionHandler handler = new ApiExceptionHandler();

    @Test
    void duplicateRequestsMapToConflict() {
        var response = handler.handleDuplicateRequest(
                new DuplicateRequestException("Request was already processed."),
                request()
        );

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        assertEquals("DUPLICATE_REQUEST", response.getBody().code());
    }

    @Test
    void invalidTransitionsMapToConflict() {
        var response = handler.handleInvalidStateTransition(
                new InvalidStateTransitionException("Order item cannot move to this status."),
                request()
        );

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        assertEquals("INVALID_STATE_TRANSITION", response.getBody().code());
    }

    @Test
    void providerFailuresMapToSanitizedBadGateway() {
        var response = handler.handleProviderIntegration(
                new ProviderIntegrationException("RRA_VSDC", "Provider returned an error", new RuntimeException()),
                request()
        );

        assertEquals(HttpStatus.BAD_GATEWAY, response.getStatusCode());
        assertEquals("PROVIDER_INTEGRATION_ERROR", response.getBody().code());
        assertEquals("An external provider request failed.", response.getBody().message());
    }

    private HttpServletRequest request() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/api/v1/test");
        return request;
    }
}
