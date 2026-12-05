package com.ema.apigateway.workflow.dto;

import com.ema.shared.execution.StepType;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/**
 * One step in a replace-steps request. A step with an ID keeps that existing step, and a step without one is added.
 */
public record ReplaceWorkflowStep(
    UUID id,
    @NotNull StepType stepType,
    String config
) {
}
