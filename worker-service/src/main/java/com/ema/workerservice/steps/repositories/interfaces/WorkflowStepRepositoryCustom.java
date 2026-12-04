package com.ema.workerservice.steps.repositories.interfaces;

import com.ema.workerservice.steps.entities.WorkflowStep;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WorkflowStepRepositoryCustom {
    Optional<WorkflowStep> findWorkflowStepById(UUID workflowStepId);

    List<WorkflowStep> listWorkflowStepsForWorkflow(UUID workflowId);
}
