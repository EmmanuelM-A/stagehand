package com.ema.workerservice.execution.repositories.interfaces;

import com.ema.shared.execution.JobExecutionStatus;

import java.util.UUID;

public interface JobExecutionRepositoryCustom {
    void updateJobExecutionStatus(UUID jobExecutionId, JobExecutionStatus status);
}
