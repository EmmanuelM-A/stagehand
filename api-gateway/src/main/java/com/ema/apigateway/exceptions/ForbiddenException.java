package com.ema.apigateway.exceptions;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;

import java.util.Map;

public class ForbiddenException extends ApiException {
    public ForbiddenException(
        String message,
        String errorCode,
        Map<String, Object> details,
        HttpHeaders headers
    ) {
        super(message, errorCode, details, HttpStatus.FORBIDDEN, headers);
    }

    public ForbiddenException(
        String message,
        String errorCode,
        Map<String, Object> details
    ) {
        super(message, errorCode, details, HttpStatus.FORBIDDEN, null);
    }

    public ForbiddenException(
        String message,
        String errorCode
    ) {
        super(message, errorCode, null, HttpStatus.FORBIDDEN, null);
    }
}
