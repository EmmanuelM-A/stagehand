package com.ema.apigateway.exceptions;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;

import java.util.Map;

public class NotFoundException extends ApiException {
    public NotFoundException(
        String message,
        String errorCode,
        Map<String, String> details,
        HttpHeaders headers
    ) {
        super(message, errorCode, details, HttpStatus.NOT_FOUND, headers);
    }

    public NotFoundException(
        String message,
        String errorCode,
        Map<String, String> details
    ) {
        super(message, errorCode, details, HttpStatus.NOT_FOUND, null);
    }

    public NotFoundException(
        String message,
        String errorCode
    ) {
        super(message, errorCode, null, HttpStatus.NOT_FOUND, null);
    }

    public NotFoundException(
        String message,
        String errorCode,
        Map<String, String> details,
        Throwable cause
    ) {
        super(message, errorCode, details, HttpStatus.NOT_FOUND, null, cause);
    }

    public NotFoundException(
        String message,
        String errorCode,
        Throwable cause
    ) {
        super(message, errorCode, null, HttpStatus.NOT_FOUND, null, cause);
    }
}
