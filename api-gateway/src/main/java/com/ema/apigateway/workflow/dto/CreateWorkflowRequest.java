package com.ema.apigateway.workflow.dto;

import java.util.List;
import java.util.UUID;

public record CreateWorkflowRequest(
    UUID userId,
    String name,
    List<CreateWorkflowStep> steps
) {
}
