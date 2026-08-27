package com.ema.apigateway.workflow.repositories.interfaces;

import com.ema.apigateway.workflow.entities.WorkflowStep;

import java.util.List;
import java.util.UUID;

public interface WorkflowStepRepositoryCustom {
    WorkflowStep create(WorkflowStep workflowStep);
    List<WorkflowStep> createMany(List<WorkflowStep> workflowSteps);
    List<WorkflowStep> findAllWorkflowStepsForTheWorkflow(UUID workflowId);
}
