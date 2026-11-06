package com.ema.workerservice.exceptions;

import lombok.Getter;

@Getter
public class LockNotAcquiredException extends RuntimeException {
    private final String errorCode;

    public LockNotAcquiredException(String message, String errorCode) {
        super(message);
        this.errorCode = errorCode;
    }
}
