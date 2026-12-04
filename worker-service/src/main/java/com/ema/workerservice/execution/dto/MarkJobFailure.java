package com.ema.workerservice.execution.dto;

import java.util.UUID;

public record MarkJobFailure(
    boolean wasFailureMarked,
    UUID workflowExecutionId,
    UUID stepId,
    boolean runFailed,
    String lastErrorMessage
) {
}
