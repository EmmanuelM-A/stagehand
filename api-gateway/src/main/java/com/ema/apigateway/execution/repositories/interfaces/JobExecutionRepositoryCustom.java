package com.ema.apigateway.execution.repositories.interfaces;

import com.ema.shared.execution.JobExecutionStatus;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public interface JobExecutionRepositoryCustom {
    void updateJobExecutionStatus(@NotNull UUID jobExecutionId, @NotNull JobExecutionStatus status);
}
