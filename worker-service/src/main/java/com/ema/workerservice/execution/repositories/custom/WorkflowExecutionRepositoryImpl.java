package com.ema.workerservice.execution.repositories.custom;

import com.ema.workerservice.exceptions.DatabaseException;
import com.ema.workerservice.execution.entities.WorkflowExecution;
import com.ema.workerservice.execution.repositories.interfaces.WorkflowExecutionRepositoryCustom;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public class WorkflowExecutionRepositoryImpl implements WorkflowExecutionRepositoryCustom {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public Optional<WorkflowExecution> findWorkflowExecutionById(UUID workflowExecutionId) {
        try {
            return Optional.ofNullable(entityManager.find(WorkflowExecution.class, workflowExecutionId));
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst retrieving the workflow execution",
                "WORKFLOW_EXECUTION_RETRIEVE_ERROR",
                e
            );
        }
    }
}
