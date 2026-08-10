package com.ema.apigateway.exceptions;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;

import java.util.Map;

/**
 * Custom base exception class for API errors.
 */
@Getter
public class ApiException extends RuntimeException {
    @NotNull private final String errorCode;
    private final Map<String, Object> details;
    @NotNull private final HttpStatus statusCode;
    private final HttpHeaders headers;

    public ApiException(
        @NotNull String message,
        @NotNull String errorCode,
        Map<String, Object> details,
        @NotNull HttpStatus status,
        HttpHeaders headers
    ) {
        super(message);
        this.errorCode = errorCode;
        this.details = details;
        this.statusCode = status;
        this.headers = headers;
    }
}
