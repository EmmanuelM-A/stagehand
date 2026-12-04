package com.ema.shared.messaging;

import com.ema.shared.execution.JobExecutionStatus;
import com.ema.shared.execution.WorkflowExecutionStatus;

import java.util.UUID;

/**
 * A status change in a workflow execution. A job event sets the job fields and leaves {@code runStatus} null,
 * and a run event sets only {@code runStatus}.
 */
public record ExecutionEvent(
    UUID executionId,
    UUID jobExecutionId,
    UUID stepId,
    JobExecutionStatus jobStatus,
    WorkflowExecutionStatus runStatus
) {
    public static ExecutionEvent job(
        UUID executionId,
        UUID jobExecutionId,
        UUID stepId,
        JobExecutionStatus jobStatus
    ) {
        return new ExecutionEvent(executionId, jobExecutionId, stepId, jobStatus, null);
    }

    public static ExecutionEvent run(UUID executionId, WorkflowExecutionStatus runStatus) {
        return new ExecutionEvent(executionId, null, null, null, runStatus);
    }
}
