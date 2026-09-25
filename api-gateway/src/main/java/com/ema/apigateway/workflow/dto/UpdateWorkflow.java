package com.ema.apigateway.workflow.dto;

import java.util.Optional;
import java.util.UUID;

public record UpdateWorkflow(
    Optional<String> newName,
    Optional<Integer> newVersion
) {}
