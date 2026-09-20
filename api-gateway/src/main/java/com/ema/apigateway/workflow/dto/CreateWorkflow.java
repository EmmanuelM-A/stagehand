package com.ema.apigateway.workflow.dto;

import java.util.List;

public record CreateWorkflow(
    String name,
    List<CreateWorkflowStep> steps
) {
}
