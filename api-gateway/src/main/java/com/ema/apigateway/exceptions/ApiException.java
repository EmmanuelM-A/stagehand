package com.ema.apigateway.exceptions;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Custom base exception class for API errors.
 * Never test an exception by its message, details or errorCode. Use only the statusCode!!!
 */
@Getter
public class ApiException extends RuntimeException {
    @NotNull private final String errorCode;
    private final Map<String, String> details;
    @NotNull private final HttpStatus statusCode;
    private final HttpHeaders headers;

    public ApiException(
        @NotNull String message,
        @NotNull String errorCode,
        Map<String, String> details,
        @NotNull HttpStatus status,
        HttpHeaders headers,
        Throwable cause
    ) {
        super(message, cause);
        this.errorCode = errorCode;
        this.details = details == null ? null : Collections.unmodifiableMap(new LinkedHashMap<>(details));
        this.statusCode = status;
        this.headers = headers == null ? null : readOnlyCopyOf(headers);
    }

    public ApiException(
        @NotNull String message,
        @NotNull String errorCode,
        Map<String, String> details,
        @NotNull HttpStatus status,
        HttpHeaders headers
    ) {
        this(message, errorCode, details, status, headers, null);
    }

    private static HttpHeaders readOnlyCopyOf(HttpHeaders headers) {
        HttpHeaders copy = new HttpHeaders();
        copy.putAll(headers);
        return HttpHeaders.readOnlyHttpHeaders(copy);
    }
}
