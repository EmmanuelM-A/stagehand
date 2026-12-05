package com.ema.apigateway.workflow.dto;


import com.ema.apigateway.workflow.entities.WorkflowStep;
import com.ema.shared.execution.StepType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.util.UUID;

public record ViewableWorkflowStep(
    @NotNull UUID id,
    @Positive int stepOrder,
    @NotNull StepType stepType,
    @NotBlank String config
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
