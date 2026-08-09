package com.ema.apigateway.exceptions;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;

import java.util.Map;

public class UnauthorizedException extends ApiException {
    public UnauthorizedException(
        String message,
        String errorCode,
        Map<String, Object> details,
        HttpHeaders headers
    ) {
        super(message, errorCode, details, HttpStatus.UNAUTHORIZED, headers);
    }

    public UnauthorizedException(
        String message,
        String errorCode,
        Map<String, Object> details
    ) {
        super(message, errorCode, details, HttpStatus.UNAUTHORIZED, null);
    }

    public UnauthorizedException(
        String message,
        String errorCode
    ) {
        super(message, errorCode, null, HttpStatus.UNAUTHORIZED, null);
    }
}
