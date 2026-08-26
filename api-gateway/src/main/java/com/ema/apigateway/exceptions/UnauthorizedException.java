package com.ema.apigateway.exceptions;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;

import java.util.Map;

public class UnauthorizedException extends ApiException {
    public UnauthorizedException(
        String message,
        String errorCode,
        Map<String, String> details,
        HttpHeaders headers
    ) {
        super(message, errorCode, details, HttpStatus.UNAUTHORIZED, headers);
    }

    public UnauthorizedException(
        String message,
        String errorCode,
        Map<String, String> details
    ) {
        super(message, errorCode, details, HttpStatus.UNAUTHORIZED, null);
    }

    public UnauthorizedException(
        String message,
        String errorCode
    ) {
        super(message, errorCode, null, HttpStatus.UNAUTHORIZED, null);
    }

    public UnauthorizedException(
        String message,
        String errorCode,
        Map<String, String> details,
        Throwable cause
    ) {
        super(message, errorCode, details, HttpStatus.UNAUTHORIZED, null, cause);
    }

    public UnauthorizedException(
        String message,
        String errorCode,
        Throwable cause
    ) {
        super(message, errorCode, null, HttpStatus.UNAUTHORIZED, null, cause);
    }
}
