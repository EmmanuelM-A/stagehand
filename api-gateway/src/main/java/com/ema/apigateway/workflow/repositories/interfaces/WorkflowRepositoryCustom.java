package com.ema.apigateway.workflow.repositories.interfaces;

import com.ema.apigateway.workflow.entities.Workflow;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.UUID;

public interface WorkflowRepositoryCustom {
    Workflow create(Workflow workflow);
    Workflow findWorkflowById(UUID workflowId, UUID userId);
    List<Workflow> listWorkflowsForUser(UUID userId, Pageable pageable);
    void deleteWorkflow(UUID workflowId, UUID userId);
    Workflow updateWorkflow(Workflow workflow, UUID workflowId, UUID userId);
}
