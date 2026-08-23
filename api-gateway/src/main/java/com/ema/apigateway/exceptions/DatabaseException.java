package com.ema.apigateway.exceptions;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;

import java.util.Map;

public class DatabaseException extends ApiException {
    public DatabaseException(
        String message,
        String errorCode,
        Map<String, Object> details,
        HttpHeaders headers
    ) {
        super(message, errorCode, details, HttpStatus.INTERNAL_SERVER_ERROR, headers);
    }

    public DatabaseException(
        String message,
        String errorCode,
        Map<String, Object> details
    ) {
        super(message, errorCode, details, HttpStatus.INTERNAL_SERVER_ERROR, null);
    }

    public DatabaseException(
        String message,
        String errorCode
    ) {
        super(message, errorCode, null, HttpStatus.INTERNAL_SERVER_ERROR, null);
    }

    public DatabaseException(
        String message,
        String errorCode,
        Map<String, Object> details,
        Throwable cause
    ) {
        super(message, errorCode, details, HttpStatus.INTERNAL_SERVER_ERROR, null, cause);
    }

    public DatabaseException(
        String message,
        String errorCode,
        Throwable cause
    ) {
        super(message, errorCode, null, HttpStatus.INTERNAL_SERVER_ERROR, null, cause);
    }
}
