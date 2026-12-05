package com.ema.workerservice.steps.repositories.interfaces;

import com.ema.workerservice.steps.entities.WorkflowStep;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WorkflowStepRepositoryCustom {
    Optional<WorkflowStep> findWorkflowStepById(UUID workflowStepId);

    /**
     * Lists the steps a run's jobs point at, in step order. These can include steps that were archived after the
     * run started.
     */
    List<WorkflowStep> listWorkflowStepsForExecution(UUID executionId);
}
