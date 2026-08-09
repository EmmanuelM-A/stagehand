package com.ema.apigateway.responses;

import java.time.Instant;
import java.util.Map;

public record ErrorResponse(
        boolean success,
        Instant timestamp,
        String message,
        ErrorInfo error
) {
    public static <T> ErrorResponse success(
            String message,
            String errorCode,
            Map<String, Object> details,
            String stackTrace
    ) {
        ErrorInfo error = new ErrorInfo(errorCode, details, stackTrace);
        return new ErrorResponse(false, Instant.now(), message, error);
    }
}
