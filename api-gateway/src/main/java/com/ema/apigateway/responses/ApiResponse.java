package com.ema.apigateway.responses;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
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

    public static <T> ResponseEntity<SuccessResponse<T>> success(
        HttpStatus status,
        String message
    ) {
        SuccessResponse<T> response = new SuccessResponse<>(true, Instant.now(), message, null);
        return ResponseEntity.status(status).body(response);
    }

    public static <T> ResponseEntity<ErrorResponse> error(
        HttpStatus status,
        String message,
        String errorCode,
        Map<String, String> details,
        String stackTrace,
        HttpHeaders headers
    ) {
        ErrorInfo errorInfo = new ErrorInfo(errorCode, details, stackTrace);
        ErrorResponse response = new ErrorResponse(false, Instant.now(), message, errorInfo);
        // NOTE: Set explicitly so an error is still written when the client only accepts another type, like an event stream.
        return ResponseEntity.status(status).headers(headers).contentType(MediaType.APPLICATION_JSON).body(response);
    }

    public static <T> ResponseEntity<ErrorResponse> error(
        HttpStatus status,
        String message,
        String errorCode,
        Map<String, String> details,
        String stackTrace
    ) {
        return ApiResponse.error(status, message, errorCode, details, stackTrace, null);
    }

    public static <T> ResponseEntity<ErrorResponse> error(
        HttpStatus status,
        String message,
        String errorCode,
        Map<String, String> details
    ) {
        return ApiResponse.error(status, message, errorCode, details, null);
    }

    public static <T> ResponseEntity<ErrorResponse> error(
        HttpStatus status,
        String message,
        String errorCode
    ) {
        return ApiResponse.error(status, message, errorCode, null, null);
    }
}
