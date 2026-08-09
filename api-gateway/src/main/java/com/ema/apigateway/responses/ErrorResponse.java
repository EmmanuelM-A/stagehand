package com.ema.apigateway.responses;

import java.time.Instant;
import java.util.Map;

public record ErrorResponse(
        boolean success,
        Instant timestamp,
        String message,
        ErrorInfo error
) {
}
