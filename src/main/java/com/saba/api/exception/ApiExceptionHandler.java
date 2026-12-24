package com.saba.api.exception;

import com.saba.api.dto.response.ApiErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.time.Instant;
import java.util.List;

@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(InvalidGuestCredentialException.class)
    public ResponseEntity<ApiErrorResponse> handleInvalidGuestCredential(
            InvalidGuestCredentialException exception,
            HttpServletRequest request
    ) {
        return error(
                HttpStatus.UNAUTHORIZED,
                ApiErrorCode.INVALID_GUEST_CREDENTIAL.name(),
                exception.getMessage(),
                request.getRequestURI(),
                List.of()
        );
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiErrorResponse> handleAccessDenied(HttpServletRequest request) {
        return error(
                HttpStatus.FORBIDDEN,
                "ACCESS_DENIED",
                "The authenticated identity is not authorized for this operation.",
                request.getRequestURI(),
                List.of()
        );
    }

    @ExceptionHandler(InvalidOrderRequestException.class)
    public ResponseEntity<ApiErrorResponse> handleInvalidOrderRequest(
            InvalidOrderRequestException exception,
            HttpServletRequest request
    ) {
        return error(
                HttpStatus.BAD_REQUEST,
                ApiErrorCode.INVALID_ORDER_REQUEST.name(),
                exception.getMessage(),
                request.getRequestURI(),
                List.of()
        );
    }

    @ExceptionHandler(InvalidReceiptSettingsException.class)
    public ResponseEntity<ApiErrorResponse> handleInvalidReceiptSettings(
            InvalidReceiptSettingsException exception,
            HttpServletRequest request
    ) {
        return error(
                HttpStatus.BAD_REQUEST,
                ApiErrorCode.INVALID_RECEIPT_SETTINGS.name(),
                exception.getMessage(),
                request.getRequestURI(),
                List.of()
        );
    }

    @ExceptionHandler(InvalidOperatingHoursException.class)
    public ResponseEntity<ApiErrorResponse> handleInvalidOperatingHours(
            InvalidOperatingHoursException exception,
            HttpServletRequest request
    ) {
        return error(
                HttpStatus.BAD_REQUEST,
                ApiErrorCode.INVALID_OPERATING_HOURS.name(),
                exception.getMessage(),
                request.getRequestURI(),
                List.of()
        );
    }

    @ExceptionHandler(RestaurantClosedException.class)
    public ResponseEntity<ApiErrorResponse> handleRestaurantClosed(
            RestaurantClosedException exception,
            HttpServletRequest request
    ) {
        return error(
                HttpStatus.CONFLICT,
                ApiErrorCode.RESTAURANT_CLOSED.name(),
                exception.getMessage(),
                request.getRequestURI(),
                List.of()
        );
    }

    @ExceptionHandler(CalendarExceptionExistsException.class)
    public ResponseEntity<ApiErrorResponse> handleCalendarExceptionExists(
            CalendarExceptionExistsException exception,
            HttpServletRequest request
    ) {
        return error(
                HttpStatus.CONFLICT,
                ApiErrorCode.CALENDAR_EXCEPTION_EXISTS.name(),
                exception.getMessage(),
                request.getRequestURI(),
                List.of()
        );
    }

    @ExceptionHandler(ActiveSessionConflictException.class)
    public ResponseEntity<ApiErrorResponse> handleActiveSessionConflict(
            ActiveSessionConflictException exception,
            HttpServletRequest request
    ) {
        return error(
                HttpStatus.CONFLICT,
                ApiErrorCode.ACTIVE_SESSION_EXISTS.name(),
                exception.getMessage(),
                request.getRequestURI(),
                List.of()
        );
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleNotFound(
            ResourceNotFoundException exception,
            HttpServletRequest request
    ) {
        return error(
                HttpStatus.NOT_FOUND,
                exception.getCode(),
                exception.getMessage(),
                request.getRequestURI(),
                List.of()
        );
    }

    @ExceptionHandler(InvalidStateTransitionException.class)
    public ResponseEntity<ApiErrorResponse> handleInvalidStateTransition(
            InvalidStateTransitionException exception,
            HttpServletRequest request
    ) {
        return error(
                HttpStatus.CONFLICT,
                ApiErrorCode.INVALID_STATE_TRANSITION.name(),
                exception.getMessage(),
                request.getRequestURI(),
                List.of()
        );
    }

    @ExceptionHandler(DuplicateRequestException.class)
    public ResponseEntity<ApiErrorResponse> handleDuplicateRequest(
            DuplicateRequestException exception,
            HttpServletRequest request
    ) {
        return error(
                HttpStatus.CONFLICT,
                ApiErrorCode.DUPLICATE_REQUEST.name(),
                exception.getMessage(),
                request.getRequestURI(),
                List.of()
        );
    }

    @ExceptionHandler(ProviderIntegrationException.class)
    public ResponseEntity<ApiErrorResponse> handleProviderIntegration(
            ProviderIntegrationException exception,
            HttpServletRequest request
    ) {
        LOGGER.warn("Provider integration failed for {}", exception.getProviderCode());
        return error(
                HttpStatus.BAD_GATEWAY,
                ApiErrorCode.PROVIDER_INTEGRATION_ERROR.name(),
                "An external provider request failed.",
                request.getRequestURI(),
                List.of()
        );
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> handleValidation(
            MethodArgumentNotValidException exception,
            HttpServletRequest request
    ) {
        List<String> details = exception.getBindingResult().getFieldErrors().stream()
                .map(this::formatFieldError)
                .sorted()
                .toList();
        return error(
                HttpStatus.BAD_REQUEST,
                ApiErrorCode.VALIDATION_FAILED.name(),
                "One or more request fields are invalid.",
                request.getRequestURI(),
                details
        );
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiErrorResponse> handleInvalidPathParameter(
            MethodArgumentTypeMismatchException exception,
            HttpServletRequest request
    ) {
        return error(
                HttpStatus.BAD_REQUEST,
                ApiErrorCode.INVALID_PARAMETER.name(),
                "Path parameter '%s' has an invalid value.".formatted(exception.getName()),
                request.getRequestURI(),
                List.of()
        );
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiErrorResponse> handleUnreadableRequest(
            HttpMessageNotReadableException exception,
            HttpServletRequest request
    ) {
        return error(
                HttpStatus.BAD_REQUEST,
                ApiErrorCode.INVALID_REQUEST_BODY.name(),
                "The request body is missing or malformed.",
                request.getRequestURI(),
                List.of()
        );
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> handleUnexpected(
            Exception exception,
            HttpServletRequest request
    ) {
        LOGGER.error("Unhandled API error for {}", request.getRequestURI(), exception);
        return error(
                HttpStatus.INTERNAL_SERVER_ERROR,
                ApiErrorCode.INTERNAL_ERROR.name(),
                "An unexpected error occurred.",
                request.getRequestURI(),
                List.of()
        );
    }

    @ExceptionHandler(InvalidPaymentRequestException.class)
    public ResponseEntity<ApiErrorResponse> handleInvalidPaymentRequest(
            InvalidPaymentRequestException exception,
            HttpServletRequest request
    ) {
        return error(
                HttpStatus.BAD_REQUEST,
                ApiErrorCode.INVALID_PAYMENT_REQUEST.name(),
                exception.getMessage(),
                request.getRequestURI(),
                List.of()
        );
    }

    @ExceptionHandler(OutboxEventNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleOutboxNotFound(
            OutboxEventNotFoundException exception,
            HttpServletRequest request
    ) {
        return error(
                HttpStatus.NOT_FOUND,
                ApiErrorCode.OUTBOX_EVENT_NOT_FOUND.name(),
                exception.getMessage(),
                request.getRequestURI(),
                List.of()
        );
    }

    private String formatFieldError(FieldError fieldError) {
        return "%s: %s".formatted(fieldError.getField(), fieldError.getDefaultMessage());
    }

    private ResponseEntity<ApiErrorResponse> error(
            HttpStatus status,
            String code,
            String message,
            String path,
            List<String> details
    ) {
        ApiErrorResponse body = new ApiErrorResponse(
                Instant.now(),
                status.value(),
                status.name(),
                code,
                message,
                path,
                details
        );
        return ResponseEntity.status(status).body(body);
    }
}