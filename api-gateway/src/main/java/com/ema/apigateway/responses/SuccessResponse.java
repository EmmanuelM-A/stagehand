package com.ema.apigateway.responses;

import java.time.Instant;


public record SuccessResponse<T>(
        boolean success,
        Instant timestamp,
        String message,
        T data
) {
}
