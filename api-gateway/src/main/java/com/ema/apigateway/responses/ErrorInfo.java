package com.ema.apigateway.responses;

import jakarta.validation.constraints.NotNull;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * An error model that captures all error information.
 */
public record ErrorInfo(
    @NotNull String code,
    Map<String, String> details,
    String stackTrace
) {
    public ErrorInfo {
        details = details == null ? null : Collections.unmodifiableMap(new LinkedHashMap<>(details));
    }
}
