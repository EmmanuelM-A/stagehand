package com.ema.workerservice.execution.dto;

import com.ema.shared.execution.JobExecutionStatus;

public record UpdateJobExecution(
    JobExecutionStatus newStatus,
    Integer newAttemptCount,
    String newLastError
) {
}
