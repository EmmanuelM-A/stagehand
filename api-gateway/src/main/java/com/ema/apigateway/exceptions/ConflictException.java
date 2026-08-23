package com.ema.apigateway.exceptions;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;

import java.util.Map;

public class ConflictException extends ApiException {
    public ConflictException(
        String message,
        String errorCode,
        Map<String, Object> details,
        HttpHeaders headers
    ) {
        super(message, errorCode, details, HttpStatus.CONFLICT, headers);
    }

    public ConflictException(
        String message,
        String errorCode,
        Map<String, Object> details
    ) {
        super(message, errorCode, details, HttpStatus.CONFLICT, null);
    }

    public ConflictException(
        String message,
        String errorCode
    ) {
        super(message, errorCode, null, HttpStatus.CONFLICT, null);
    }

    public ConflictException(
        String message,
        String errorCode,
        Map<String, Object> details,
        Throwable cause
    ) {
        super(message, errorCode, details, HttpStatus.CONFLICT, null, cause);
    }

    public ConflictException(
        String message,
        String errorCode,
        Throwable cause
    ) {
        super(message, errorCode, null, HttpStatus.CONFLICT, null, cause);
    }
}
