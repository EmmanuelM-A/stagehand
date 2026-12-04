package com.ema.apigateway.workflow.dto;

import com.ema.shared.execution.StepType;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record CreateWorkflowStep(
    UUID workflowId,
    @NotNull StepType stepType,
    String config
) {
}
