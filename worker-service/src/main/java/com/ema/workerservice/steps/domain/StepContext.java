package com.ema.workerservice.steps.domain;

import com.ema.shared.execution.StepType;
import tools.jackson.databind.JsonNode;

import java.util.UUID;

public record StepContext(
    UUID jobExecutionId,
    UUID executionId,
    UUID stepId,
    StepType stepType,
    int stepOrder,
    JsonNode config
) {
}
