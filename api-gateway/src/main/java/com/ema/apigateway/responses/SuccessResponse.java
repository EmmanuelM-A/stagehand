package com.ema.apigateway.responses;

import jakarta.validation.constraints.NotNull;

import java.time.Instant;

/**
 * The standard response shape for successful API responses.
 */
public record SuccessResponse<T>(
        @NotNull boolean success,
        @NotNull Instant timestamp,
        @NotNull String message,
        T data
) {
}
