package com.ema.apigateway.workflow.dto;


import com.ema.apigateway.workflow.entities.WorkflowStep;
import com.ema.shared.execution.StepType;

import java.util.UUID;

public record ViewableWorkflowStep(
    UUID id,
    int stepOrder,
    StepType stepType,
    String config
) {
    public static ViewableWorkflowStep toViewable(WorkflowStep step) {
        return new ViewableWorkflowStep(
            step.getId(),
            step.getStepOrder(),
            step.getStepType(),
            step.getConfig()
        );
    }
}
