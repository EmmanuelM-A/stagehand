package com.ema.apigateway.workflow.dto;

import java.util.UUID;

public record ViewableWorkflowStep(
    UUID workflowId,
    int stepOrder,
    String stepType
) {} // TODO: Add config field but sanitize it to avoid exposing sensitive information. ViewableConfig
