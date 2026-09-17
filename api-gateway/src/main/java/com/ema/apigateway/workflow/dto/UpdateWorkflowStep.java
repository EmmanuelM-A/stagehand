package com.ema.apigateway.workflow.dto;

import tools.jackson.databind.JsonNode;

public record UpdateWorkflowStep(
    int newStepOrder,
    JsonNode newConfig
) {}
