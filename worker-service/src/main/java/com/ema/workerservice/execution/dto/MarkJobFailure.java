package com.ema.workerservice.execution.dto;

import java.util.Optional;
import java.util.UUID;

public record MarkJobFailure(
    boolean wasFailureMarked,
    UUID workflowExecutionId
) {
}
