package com.ema.apigateway.exceptions;

import lombok.Getter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;

import java.util.Map;

/**
 * Custom base exception class for API errors.
 */
@Getter
public class ApiException extends RuntimeException {
    private final String errorCode;
    private final Map<String, Object> details;
    private final HttpStatus status;
    private final HttpHeaders headers;

    public ApiException(
        String message,
        String errorCode,
        Map<String, Object> details,
        HttpStatus status,
        HttpHeaders headers
    ) {
        super(message);
        this.errorCode = errorCode;
        this.details = details;
        this.status = status;
        this.headers = headers;
    }
}
