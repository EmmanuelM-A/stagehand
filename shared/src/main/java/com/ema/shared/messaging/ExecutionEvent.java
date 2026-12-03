package com.ema.shared.messaging;

import com.ema.shared.execution.JobExecutionStatus;
import com.ema.shared.execution.WorkflowExecutionStatus;

import java.util.UUID;

/**
 * An event that represents the execution status of a job and workflow.
 */
public record ExecutionEvent(
    UUID executionId,
    UUID jobExecutionId,
    UUID StepId,
    JobExecutionStatus jobStatus,
    WorkflowExecutionStatus runStatus
) {}
