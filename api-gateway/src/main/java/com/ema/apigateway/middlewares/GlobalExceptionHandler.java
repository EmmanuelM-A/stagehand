package com.ema.apigateway.middlewares;

import com.ema.apigateway.config.settings.ApplicationSettings;
import com.ema.apigateway.exceptions.ApiException;
import com.ema.apigateway.responses.ApiResponse;
import com.ema.apigateway.responses.ErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.LinkedHashMap;
import java.util.Map;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {
    private final ApplicationSettings appSettings;

    public GlobalExceptionHandler(ApplicationSettings appSettings) {
        this.appSettings = appSettings;
    }

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ErrorResponse> handleApiExceptions(
        ApiException exception,
        HttpServletRequest request
    ) {
        HttpHeaders headers = exception.getHeaders() != null ? exception.getHeaders() : new HttpHeaders();

        if (exception.getStatusCode().is4xxClientError()) {
            log.warn(
                "ApiException[path: {}, statusCode: {}, errorCode: {}, errorDetails: {}]",
                request.getRequestURI(),
                exception.getStatusCode(),
                exception.getErrorCode(),
                exception.getDetails(),
                exception
            );
        } else {
            log.error(
                "ApiException[path: {}, statusCode: {}, errorCode: {}, errorDetails: {}]",
                request.getRequestURI(),
                exception.getStatusCode(),
                exception.getErrorCode(),
                exception.getDetails(),
                exception
            );
        }

        return ApiResponse.error(
            exception.getStatusCode(),
            exception.getMessage(),
            exception.getErrorCode(),
            exception.getDetails(),
            isDevelopment() ? stackTraceOf(exception) : null,
            headers
        );
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ErrorResponse> handleResponseStatusExceptions(
        ResponseStatusException exception,
        HttpServletRequest request
    ) {
        log.warn(
            "ResponseStatusException[path: {}, statusCode: {}, reason: {}]",
            request.getRequestURI(),
            exception.getStatusCode(),
            exception.getReason()
        );

        return ApiResponse.error(
            (HttpStatus) exception.getStatusCode(),
            exception.getReason() != null ? exception.getReason() : "HTTP Exception occurred",
            "HTTP_EXCEPTION",
            Map.of("detail", String.valueOf(exception.getReason())),
            isDevelopment() ? stackTraceOf(exception) : null
        );
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnhandledExceptions(
        Exception exception,
        HttpServletRequest request
    ) {
        String errorMsg = (exception.getMessage() != null && !exception.getMessage().isBlank())
            ? exception.getMessage()
            : "An unexpected error occurred";

        log.error("UnhandledException | path: {}", request.getRequestURI(), exception);

        return ApiResponse.error(
            HttpStatus.INTERNAL_SERVER_ERROR,
            errorMsg,
            "UNHANDLED_EXCEPTION",
            null,
            isDevelopment() ? stackTraceOf(exception) : null
        );
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidationExceptions(
        MethodArgumentNotValidException exception
    ) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();

        for (FieldError error : exception.getBindingResult().getFieldErrors()) {
            fieldErrors.putIfAbsent(error.getField(), error.getDefaultMessage());
        }

        return ApiResponse.error(
            HttpStatus.UNPROCESSABLE_CONTENT,
            "Validation failed for the request",
            "VALIDATION_ERROR",
            fieldErrors,
            isDevelopment() ? stackTraceOf(exception) : null
        );
    }

    @ExceptionHandler({
        HttpMessageNotReadableException.class,
        MethodArgumentTypeMismatchException.class
    })
    public ResponseEntity<ErrorResponse> handleBadRequestExceptions(
        Exception exception,
        HttpServletRequest request
    ) {
        log.warn("BadRequestException[path: {}, message: {}]", request.getRequestURI(), exception.getMessage());

        return ApiResponse.error(
            HttpStatus.BAD_REQUEST,
            "Malformed request payload or parameter type mismatch",
            "BAD_REQUEST_PAYLOAD",
            Map.of("detail", exception.getLocalizedMessage()),
            isDevelopment() ? stackTraceOf(exception) : null
        );
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ErrorResponse> handleConstraintViolationExceptions(
        ConstraintViolationException exception
    ) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();

        exception.getConstraintViolations().forEach(violation ->
            fieldErrors.putIfAbsent(violation.getPropertyPath().toString(), violation.getMessage())
        );

        return ApiResponse.error(
            HttpStatus.UNPROCESSABLE_CONTENT,
            "Validation failed for request parameters",
            "VALIDATION_ERROR",
            fieldErrors,
            isDevelopment() ? stackTraceOf(exception) : null
        );
    }

    // /////////////////////////////// HELPER FUNCTIONS ///////////////////////////////

    private boolean isDevelopment() {
        return "development".equals(appSettings.env());
    }

    private String stackTraceOf(Throwable ex) {
        StringWriter sw = new StringWriter();
        ex.printStackTrace(new PrintWriter(sw));
        return sw.toString();
    }
}
