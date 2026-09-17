package com.ema.apigateway.workflow.repositories.custom;

import com.ema.apigateway.exceptions.DatabaseException;
import com.ema.apigateway.workflow.entities.WorkflowStep;
import com.ema.apigateway.workflow.repositories.interfaces.WorkflowStepRepositoryCustom;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public class WorkflowStepRepositoryImpl implements WorkflowStepRepositoryCustom {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public int createMany(List<WorkflowStep> workflowSteps) {
        if (workflowSteps == null || workflowSteps.isEmpty()) return 0;

        try {
            final int batchSize = 50; // TODO: Add to settings
            for (int i = 0; i < workflowSteps.size(); i++) {
                entityManager.persist(workflowSteps.get(i));
                if (i > 0 && i % batchSize == 0) {
                    entityManager.flush();
                    entityManager.clear();
                }
            }
            return workflowSteps.size();
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst creating workflow steps",
                "ERROR_CREATING_WORKFLOW_STEPS",
                e
            );
        }
    }

    @Override
    public List<WorkflowStep> findWorkflowStepsForWorkflow(UUID workflowId, Pageable pagination) {
        try {
            return entityManager.createQuery(
                "SELECT step FROM WorkflowStep step " +
                    "WHERE step.workflowId = :workflowId " +
                    "ORDER BY step.stepOrder ASC",
                WorkflowStep.class
            ).setParameter("workflowId", workflowId)
             .setFirstResult((int) pagination.getOffset())
             .setMaxResults(pagination.getPageSize())
             .getResultList();
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst retrieving workflow steps for a workflow",
                "ERROR_RETRIEVING_WORKFLOW_STEPS",
                e
            );
        }
    }
}
