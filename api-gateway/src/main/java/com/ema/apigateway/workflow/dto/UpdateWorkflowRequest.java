package com.ema.apigateway.workflow.dto;

import java.util.Optional;
import java.util.UUID;

public record UpdateWorkflowRequest(
    UUID owner,
    UUID workflowId,
    Optional<String> newName,
    Optional<Integer> newVersion
) {}
