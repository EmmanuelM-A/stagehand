package com.ema.workerservice.exceptions;

import lombok.Getter;

/**
 * Thrown by a step handler when retrying would give the same result, e.g. a malformed CSV.
 * The job fails straight away with no retries, and the message is stored as the job's last error,
 * so it must be readable by the user.
 */
@Getter
public class StepFailedException extends RuntimeException {
    private final String errorCode;

    public StepFailedException(String message, String errorCode) {
        super(message);
        this.errorCode = errorCode;
    }
}
