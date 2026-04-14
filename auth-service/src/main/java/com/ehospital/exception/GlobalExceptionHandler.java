package com.ehospital.exception;

import java.time.Instant;
import java.util.List;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.ehospital.dto.ApiEnvelope;

import jakarta.servlet.http.HttpServletRequest;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiEnvelope<ErrorResponse>> handleApiException(
            ApiException exception,
            HttpServletRequest request) {
        HttpStatus status = exception.getStatus();
        if (status == HttpStatus.UNAUTHORIZED) {
            log.debug("API error on {} {}: {}", request.getMethod(), request.getRequestURI(), exception.getMessage());
        } else {
            log.warn("API error on {} {}: {}", request.getMethod(), request.getRequestURI(), exception.getMessage());
        }
        ErrorResponse detail = buildErrorResponse(status, exception.getMessage(), request.getRequestURI());
        return ResponseEntity.status(status)
                .body(ApiEnvelope.fail(status.value(), exception.getMessage(), detail));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiEnvelope<ErrorResponse>> handleHttpMessageNotReadable(
            HttpMessageNotReadableException exception,
            HttpServletRequest request) {
        Throwable cause = exception.getMostSpecificCause();
        String message =
                cause != null && cause.getMessage() != null ? cause.getMessage() : exception.getMessage();
        log.warn("Unreadable request body on {} {}: {}", request.getMethod(), request.getRequestURI(), message);
        ErrorResponse detail = buildErrorResponse(HttpStatus.BAD_REQUEST, message, request.getRequestURI());
        return ResponseEntity.badRequest()
                .body(ApiEnvelope.fail(HttpStatus.BAD_REQUEST.value(), "Invalid request body", detail));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiEnvelope<ErrorResponse>> handleValidation(
            MethodArgumentNotValidException exception,
            HttpServletRequest request) {
        List<FieldError> fieldErrors = exception.getBindingResult().getFieldErrors();
        String message =
                fieldErrors.size() == 1
                        ? fieldErrors.get(0).getDefaultMessage()
                        : fieldErrors.stream()
                                .map(this::formatFieldError)
                                .collect(Collectors.joining("; "));

        log.warn("Validation error on {} {}: {}", request.getMethod(), request.getRequestURI(), message);
        ErrorResponse detail = buildErrorResponse(HttpStatus.BAD_REQUEST, message, request.getRequestURI());
        return ResponseEntity.badRequest()
                .body(ApiEnvelope.fail(HttpStatus.BAD_REQUEST.value(), message, detail));
    }

    @ExceptionHandler({AccessDeniedException.class, AuthorizationDeniedException.class})
    public ResponseEntity<ApiEnvelope<ErrorResponse>> handleAccessDenied(
            Exception exception,
            HttpServletRequest request) {
        // Method security (@PreAuthorize) throws AuthorizationDeniedException; web security can throw AccessDeniedException.
        log.warn("Access denied on {} {}: {}", request.getMethod(), request.getRequestURI(), exception.getMessage());
        ErrorResponse detail = buildErrorResponse(HttpStatus.FORBIDDEN, "Access denied", request.getRequestURI());
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ApiEnvelope.fail(HttpStatus.FORBIDDEN.value(), "Access denied", detail));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiEnvelope<ErrorResponse>> handleUnexpected(
            Exception exception,
            HttpServletRequest request) {
        log.error("Unexpected error on {} {}", request.getMethod(), request.getRequestURI(), exception);
        ErrorResponse detail = buildErrorResponse(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "An unexpected error occurred",
                request.getRequestURI());
        return ResponseEntity.internalServerError()
                .body(ApiEnvelope.fail(
                        HttpStatus.INTERNAL_SERVER_ERROR.value(),
                        "An unexpected error occurred",
                        detail));
    }

    /** Used when multiple fields fail; keeps field name for disambiguation. */
    private String formatFieldError(FieldError error) {
        return error.getField() + ": " + error.getDefaultMessage();
    }

    private ErrorResponse buildErrorResponse(HttpStatus status, String message, String path) {
        return ErrorResponse.builder()
                .timestamp(Instant.now())
                .status(status.value())
                .error(status.getReasonPhrase())
                .message(message)
                .path(path)
                .build();
    }
}
