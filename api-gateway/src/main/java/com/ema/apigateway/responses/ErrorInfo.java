package com.ema.apigateway.responses;

import java.util.Map;

/**
 * An error model that captures all error information.
 */
public record ErrorInfo(
    String code,
    Map<String, Object> details,
    String stackTrace
) {
    public ErrorInfo(String code, Map<String, Object> details, String stackTrace) {
        this.code = code;
        this.details = details;
        this.stackTrace = stackTrace;
    }
}
