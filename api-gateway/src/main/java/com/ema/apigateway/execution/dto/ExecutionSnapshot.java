package com.ema.apigateway.execution.dto;

import java.util.List;

public record ExecutionSnapshot(
    ViewableWorkflowExecution execution,
    List<ViewableJobExecution> jobs
) {
    public ExecutionSnapshot {
        jobs = List.copyOf(jobs);
    }
}
