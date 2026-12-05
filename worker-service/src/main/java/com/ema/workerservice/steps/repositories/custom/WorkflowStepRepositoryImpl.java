package com.ema.workerservice.steps.repositories.custom;

import com.ema.workerservice.exceptions.DatabaseException;
import com.ema.workerservice.steps.entities.WorkflowStep;
import com.ema.workerservice.steps.repositories.interfaces.WorkflowStepRepositoryCustom;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class WorkflowStepRepositoryImpl implements WorkflowStepRepositoryCustom {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public Optional<WorkflowStep> findWorkflowStepById(UUID workflowStepId) {
        try {
            return Optional.ofNullable(entityManager.find(WorkflowStep.class, workflowStepId));
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst retrieving the workflow step",
                "WORKFLOW_STEP_RETRIEVE_ERROR",
                e
            );
        }
    }

    @Override
    public List<WorkflowStep> listWorkflowStepsForExecution(UUID executionId) {
        try {
            return entityManager.createQuery(
                    "SELECT step FROM WorkflowStep step " +
                        "WHERE step.id IN (" +
                        "SELECT job.stepId FROM JobExecution job WHERE job.executionId = :executionId" +
                        ") " +
                        "ORDER BY step.stepOrder ASC",
                    WorkflowStep.class
                )
                .setParameter("executionId", executionId)
                .getResultList();
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst retrieving the workflow steps for a workflow execution",
                "WORKFLOW_STEPS_RETRIEVE_ERROR",
                e
            );
        }
    }
}
