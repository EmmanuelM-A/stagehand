package com.ema.apigateway.exceptions;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;

import java.util.Map;

public class UnprocessableEntityException extends ApiException {
    public UnprocessableEntityException(
        String message,
        String errorCode,
        Map<String, String> details,
        HttpHeaders headers
    ) {
        super(message, errorCode, details, HttpStatus.UNPROCESSABLE_CONTENT, headers);
    }

    public UnprocessableEntityException(
        String message,
        String errorCode,
        Map<String, String> details
    ) {
        super(message, errorCode, details, HttpStatus.UNPROCESSABLE_CONTENT, null);
    }

    public UnprocessableEntityException(
        String message,
        String errorCode
    ) {
        super(message, errorCode, null, HttpStatus.UNPROCESSABLE_CONTENT, null);
    }

    public UnprocessableEntityException(
        String message,
        String errorCode,
        Map<String, String> details,
        Throwable cause
    ) {
        super(message, errorCode, details, HttpStatus.UNPROCESSABLE_CONTENT, null, cause);
    }

    public UnprocessableEntityException(
        String message,
        String errorCode,
        Throwable cause
    ) {
        super(message, errorCode, null, HttpStatus.UNPROCESSABLE_CONTENT, null, cause);
    }
}
