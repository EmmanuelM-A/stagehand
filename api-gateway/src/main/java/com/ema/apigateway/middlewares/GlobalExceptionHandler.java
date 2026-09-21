package com.ema.apigateway.middlewares;

import com.ema.apigateway.config.settings.ApplicationSettings;
import com.ema.apigateway.exceptions.ApiException;
import com.ema.apigateway.responses.ApiResponse;
import com.ema.apigateway.responses.ErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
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

    // /////////////////////////////// MAIN EXCEPTION HANDLERS ///////////////////////////////

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ErrorResponse> handleApiExceptions(ApiException exception, HttpServletRequest request) {
        ErrorResponse response = ApiResponse.error(
            exception.getMessage(),
            exception.getErrorCode(),
            exception.getDetails(),
            isDevelopment() ? stackTraceOf(exception) : null
        );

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

        return ResponseEntity.status(exception.getStatusCode()).headers(headers).body(response);
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ErrorResponse> handleResponseStatusExceptions(ResponseStatusException exception, HttpServletRequest request) {
        ErrorResponse response = ApiResponse.error(
            exception.getMessage(),
            "HTTP_EXCEPTION",
            Map.of("detail", String.valueOf(exception.getReason())),
            isDevelopment() ? stackTraceOf(exception) : null
        );

        log.warn(
            "ResponseStatusException[path: {}, statusCode: {}, reason: {}]",
            request.getRequestURI(),
            exception.getStatusCode(),
            exception.getReason()
        );

        return ResponseEntity.status(exception.getStatusCode()).body(response);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnhandledExceptions(
        Exception exception,
        HttpServletRequest request
    ) {
        String errorMsg = (exception.getMessage() != null && !exception.getMessage().isBlank())
            ? exception.getMessage()
            : "An unexpected error occurred";
        ErrorResponse response = ApiResponse.error(
            errorMsg,
            "INTERNAL_SERVER_ERROR",
            null,
            isDevelopment() ? stackTraceOf(exception) : null
        );

        log.error("UnhandledException[path: {}]", request.getRequestURI(), exception);

        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
    }

    // /////////////////////////////// SPECIFIC EXCEPTION HANDLERS ///////////////////////////////

    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT) // TODO: Check if this is even needed!
    public ResponseEntity<ErrorResponse> handleValidationExceptions(
        MethodArgumentNotValidException exception
    ) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();

        for (FieldError error : exception.getBindingResult().getFieldErrors()) {
            fieldErrors.putIfAbsent(error.getField(), error.getDefaultMessage());
        }

        ErrorResponse response = ApiResponse.error(
            "Validation failed for the request",
            "VALIDATION_ERROR",
            fieldErrors,
            isDevelopment() ? stackTraceOf(exception) : null
        );

        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_CONTENT).body(response);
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
