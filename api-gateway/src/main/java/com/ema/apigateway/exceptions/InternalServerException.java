package com.ema.apigateway.exceptions;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;

import java.util.Map;

public class InternalServerException extends ApiException {
    public InternalServerException(
        String message,
        String errorCode,
        Map<String, String> details,
        HttpHeaders headers
    ) {
        super(message, errorCode, details, HttpStatus.INTERNAL_SERVER_ERROR, headers);
    }

    public InternalServerException(
        String message,
        String errorCode,
        Map<String, String> details
    ) {
        super(message, errorCode, details, HttpStatus.INTERNAL_SERVER_ERROR, null);
    }

    public InternalServerException(
        String message,
        String errorCode
    ) {
        super(message, errorCode, null, HttpStatus.INTERNAL_SERVER_ERROR, null);
    }

    public InternalServerException(
        String message,
        String errorCode,
        Map<String, String> details,
        Throwable cause
    ) {
        super(message, errorCode, details, HttpStatus.INTERNAL_SERVER_ERROR, null, cause);
    }

    public InternalServerException(
        String message,
        String errorCode,
        Throwable cause
    ) {
        super(message, errorCode, null, HttpStatus.INTERNAL_SERVER_ERROR, null, cause);
    }
}
