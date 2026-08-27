package com.ema.apigateway.workflow.dto;

import java.util.UUID;

public record ViewableWorkflowStep(
    UUID workflowId,
    int stepOrder,
    String stepType
) {} // NOTE: Consider adding config but it will need a JSON representation
