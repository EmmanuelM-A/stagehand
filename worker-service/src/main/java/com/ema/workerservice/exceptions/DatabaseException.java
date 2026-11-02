package com.ema.workerservice.exceptions;

import lombok.Getter;

@Getter
public class DatabaseException extends RuntimeException {
    private final String errorCode;

    public DatabaseException(String message, String errorCode) {
        super(message);
        this.errorCode = errorCode;
    }

    public DatabaseException(String message, String errorCode, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }
}
