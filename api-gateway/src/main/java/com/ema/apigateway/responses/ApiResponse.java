package com.ema.apigateway.responses;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.time.Instant;
import java.util.Map;

/**
 * A utility class for creating API responses.
 */
public class ApiResponse {
    private ApiResponse() {
        /* This utility class should not be instantiated */
    }

    public static <T> ResponseEntity<SuccessResponse<T>> success(
        HttpStatus status,
        String message,
        T data
    ) {
        SuccessResponse<T> response = new SuccessResponse<>(true, Instant.now(), message, data);
        return ResponseEntity.status(status).body(response);
    }

    public static <T> SuccessResponse<T> success(String message, T data) {
        return new SuccessResponse<>(true, Instant.now(), message, data);
    }

    public static <T> ResponseEntity<SuccessResponse<T>> success(
        HttpStatus status,
        String message
    ) {
        SuccessResponse<T> response = new SuccessResponse<>(true, Instant.now(), message, null);
        return ResponseEntity.status(status).body(response);
    }

    public static <T> SuccessResponse<T> success(String message) {
        return success(message, null);
    }

    public static ErrorResponse error(
            String message,
            String errorCode,
            Map<String, String> details,
            String stackTrace
    ) {
        ErrorInfo error = new ErrorInfo(errorCode, details, stackTrace);
        return new ErrorResponse(false, Instant.now(), message, error);
    }

    public static ErrorResponse error(
            String message,
            String errorCode,
            Map<String, String> details
    ) {
        ErrorInfo error = new ErrorInfo(errorCode, details, null);
        return new ErrorResponse(false, Instant.now(), message, error);
    }

    public static ErrorResponse error(
            String message,
            String errorCode
    ) {
        ErrorInfo error = new ErrorInfo(errorCode, null, null);
        return new ErrorResponse(false, Instant.now(), message, error);
    }
}
