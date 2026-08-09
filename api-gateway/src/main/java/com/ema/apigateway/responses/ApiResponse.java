package com.ema.apigateway.responses;

import java.time.Instant;
import java.util.Map;

public class ApiResponse<T> {
    public static <T> SuccessResponse<T> success(String message, T data) {
        return new SuccessResponse<>(true, Instant.now(), message, data);
    }

    public static <T> SuccessResponse<T> success(String message) {
        return success(message, null);
    }

    public static <T> ErrorResponse error(
            String message,
            String errorCode,
            Map<String, Object> details,
            String stackTrace
    ) {
        ErrorInfo error = new ErrorInfo(errorCode, details, stackTrace);
        return new ErrorResponse(false, Instant.now(), message, error);
    }

    public static <T> ErrorResponse error(
            String message,
            String errorCode,
            Map<String, Object> details
    ) {
        ErrorInfo error = new ErrorInfo(errorCode, details, null);
        return new ErrorResponse(false, Instant.now(), message, error);
    }

    public static <T> ErrorResponse error(
            String message,
            String errorCode
    ) {
        ErrorInfo error = new ErrorInfo(errorCode, null, null);
        return new ErrorResponse(false, Instant.now(), message, error);
    }
}
