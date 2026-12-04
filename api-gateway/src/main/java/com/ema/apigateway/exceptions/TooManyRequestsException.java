package com.ema.apigateway.exceptions;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;

import java.util.Map;

public class TooManyRequestsException extends ApiException {
    public TooManyRequestsException(
        String message,
        String errorCode,
        Map<String, String> details,
        HttpHeaders headers
    ) {
        super(message, errorCode, details, HttpStatus.TOO_MANY_REQUESTS, headers);
    }

    public TooManyRequestsException(
        String message,
        String errorCode,
        Map<String, String> details
    ) {
        super(message, errorCode, details, HttpStatus.TOO_MANY_REQUESTS, null);
    }

    public TooManyRequestsException(
        String message,
        String errorCode
    ) {
        super(message, errorCode, null, HttpStatus.TOO_MANY_REQUESTS, null);
    }

    public TooManyRequestsException(
        String message,
        String errorCode,
        Map<String, String> details,
        Throwable cause
    ) {
        super(message, errorCode, details, HttpStatus.TOO_MANY_REQUESTS, null, cause);
    }

    public TooManyRequestsException(
        String message,
        String errorCode,
        Throwable cause
    ) {
        super(message, errorCode, null, HttpStatus.TOO_MANY_REQUESTS, null, cause);
    }
}
