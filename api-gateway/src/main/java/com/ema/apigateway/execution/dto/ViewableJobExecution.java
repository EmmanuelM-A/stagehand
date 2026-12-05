package com.ema.apigateway.execution.dto;

import com.ema.apigateway.execution.entities.JobExecution;
import com.ema.apigateway.workflow.entities.WorkflowStep;
import com.ema.shared.execution.JobExecutionStatus;
import com.ema.shared.execution.StepType;

import java.time.Instant;
import java.util.UUID;

public record ViewableJobExecution(
    UUID id,
    UUID stepId,
    int stepOrder,
    StepType stepType,
    JobExecutionStatus status,
    int attemptCount,
    String lastError,
    Instant startedAt,
    Instant finishedAt
) {
    public static ViewableJobExecution toViewable(JobExecution jobExecution, WorkflowStep step) {
        return new ViewableJobExecution(
            jobExecution.getId(),
            jobExecution.getStepId(),
            step.getStepOrder(),
            step.getStepType(),
            jobExecution.getStatus(),
            jobExecution.getAttemptCount(),
            jobExecution.getLastError(),
            jobExecution.getStartedAt(),
            jobExecution.getFinishedAt()
        );
    }
}
