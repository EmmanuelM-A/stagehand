package com.ema.apigateway.workflow.repositories.interfaces;

import com.ema.apigateway.workflow.entities.Workflow;

import java.util.List;
import java.util.UUID;

public interface WorkflowRepositoryCustom {
    Workflow create(Workflow workflow);
    Workflow findWorkflowById(UUID workflowId);
    List<Workflow> findAllWorkflowsForTheUser(UUID userId);
}
