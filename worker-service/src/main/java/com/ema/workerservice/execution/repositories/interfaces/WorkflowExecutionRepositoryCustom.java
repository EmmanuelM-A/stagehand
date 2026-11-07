package com.ema.workerservice.execution.repositories.interfaces;

import com.ema.workerservice.execution.entities.WorkflowExecution;

import java.util.Optional;
import java.util.UUID;

public interface WorkflowExecutionRepositoryCustom {
    Optional<WorkflowExecution> findWorkflowExecutionById(UUID workflowExecutionId);
}
