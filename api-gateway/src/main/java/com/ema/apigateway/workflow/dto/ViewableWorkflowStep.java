package com.ema.apigateway.workflow.dto;


import com.ema.shared.execution.StepType;

public record ViewableWorkflowStep(
    int stepOrder,
    StepType stepType
) {} // TODO: Add config field but sanitize it to avoid exposing sensitive information. ViewableConfig
