package com.ema.apigateway.workflow.dto;

import com.ema.shared.execution.StepType;
import jakarta.validation.constraints.NotNull;

public record CreateWorkflowStep(
    @NotNull StepType stepType,
    String config
) {
}
