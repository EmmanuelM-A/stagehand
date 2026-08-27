package com.ema.apigateway.responses;

import jakarta.validation.constraints.NotNull;

import java.util.Map;

/**
 * An error model that captures all error information.
 */
public record ErrorInfo(
    @NotNull String code,
    Map<String, String> details,
    String stackTrace
) {}
