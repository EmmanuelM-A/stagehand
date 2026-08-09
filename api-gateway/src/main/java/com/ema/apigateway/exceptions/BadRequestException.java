package com.ema.apigateway.exceptions;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;

import java.util.Map;

public class BadRequestException extends ApiException {
    public BadRequestException(
        String message,
        String errorCode,
        Map<String, Object> details,
        HttpHeaders headers
    ) {
        super(message, errorCode, details, HttpStatus.BAD_REQUEST, headers);
    }

    public BadRequestException(
        String message,
        String errorCode,
        Map<String, Object> details
    ) {
        super(message, errorCode, details, HttpStatus.BAD_REQUEST, null);
    }

    public BadRequestException(
        String message,
        String errorCode
    ) {
        super(message, errorCode, null, HttpStatus.BAD_REQUEST, null);
    }
}
