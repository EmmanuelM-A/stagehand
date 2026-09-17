package com.ema.apigateway.workflow.dto;

import com.ema.apigateway.workflow.domain.StepType;

import java.util.UUID;

public record CreateWorkflowStep(
    UUID workflowId,
    StepType stepType,
    String config
) {
}
