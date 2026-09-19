package com.ema.apigateway.workflow.repositories.interfaces;

import com.ema.apigateway.workflow.entities.WorkflowStep;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.UUID;

public interface WorkflowStepRepositoryCustom {
    int createMany(List<WorkflowStep> workflowSteps);
    List<WorkflowStep> findWorkflowStepsForWorkflow(UUID workflowId, Pageable pagination);
    void updateMany(List<WorkflowStep> updatedWorkflowSteps);
}
