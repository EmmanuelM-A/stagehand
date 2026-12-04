package com.ema.apigateway.responses;

import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.Map;

/**
 * The standard response shape for un successful API responses also known as error responses.
 */
public record ErrorResponse(
    @NotNull boolean success,
    @NotNull Instant timestamp,
    @NotNull String message,
    @NotNull ErrorInfo error
) {
}
