package com.ema.apigateway.workflow.dto;

import java.util.Optional;
import java.util.UUID;

public record UpdateWorkflowStep(
    UUID id,
    Optional<Integer> newStepOrder,
    Optional<String> newConfig
) {}
