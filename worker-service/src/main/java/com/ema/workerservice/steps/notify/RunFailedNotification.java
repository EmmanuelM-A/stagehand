package com.ema.workerservice.steps.notify;

import com.ema.shared.execution.StepType;

import java.util.UUID;

public record RunFailedNotification(
    String ownerEmail,
    String workflowName,
    UUID executionId,
    StepType stepType,
    int stepOrder,
    String lastError
) {
    public static String stepName(int stepOrder, StepType stepType) {
        return String.format("Step %d (%s)", stepOrder, stepType.name());
    }
}
