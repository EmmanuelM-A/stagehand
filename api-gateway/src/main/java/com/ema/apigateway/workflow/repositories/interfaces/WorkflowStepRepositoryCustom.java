package com.ema.apigateway.workflow.repositories.interfaces;

import com.ema.apigateway.workflow.entities.WorkflowStep;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.UUID;

// TODO: Remove ownership checks from repository layer and move them to service layer.

public interface WorkflowStepRepositoryCustom {
    int createMany(List<WorkflowStep> workflowSteps);
    WorkflowStep findWorkflowStepById(UUID id);
    List<WorkflowStep> findWorkflowStepsForWorkflow(UUID workflowId, Pageable pageable);
    void updateMany(List<WorkflowStep> updatedWorkflowSteps);
}
