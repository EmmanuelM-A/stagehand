package com.ema.apigateway.execution.dto;

import com.ema.apigateway.execution.entities.WorkflowExecution;
import com.ema.shared.execution.WorkflowExecutionStatus;

import java.time.Instant;
import java.util.UUID;

public record ViewableWorkflowExecution(
    UUID id,
    UUID workflowId,
    WorkflowExecutionStatus status,
    Instant startedAt,
    Instant finishedAt,
    UUID inputFileId,
    UUID reportFileId
) {
    public static ViewableWorkflowExecution toViewable(WorkflowExecution workflowExecution) {
        return new ViewableWorkflowExecution(
            workflowExecution.getId(),
            workflowExecution.getWorkflowId(),
            workflowExecution.getStatus(),
            workflowExecution.getStartedAt(),
            workflowExecution.getFinishedAt(),
            workflowExecution.getInputFileId(),
            workflowExecution.getReportFileId()
        );
    }
}
