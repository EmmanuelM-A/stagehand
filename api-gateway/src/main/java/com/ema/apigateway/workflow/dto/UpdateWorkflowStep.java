package com.ema.apigateway.workflow.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.util.Optional;
import java.util.UUID;

public record UpdateWorkflowStep(
    @NotNull UUID id,
    Optional<@PositiveOrZero Integer> newStepOrder,
    Optional<String> newConfig
) {}
