package com.ema.workerservice.execution.dto;

import java.util.UUID;

public record WorkflowExecutionDetails(
    UUID ownerId,
    String ownerEmail,
    String workflowName
) {}
