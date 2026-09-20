package com.ema.apigateway.workflow.repositories.custom;

import com.ema.apigateway.config.settings.RepositorySettings;
import com.ema.apigateway.exceptions.DatabaseException;
import com.ema.apigateway.workflow.entities.WorkflowStep;
import com.ema.apigateway.workflow.repositories.interfaces.WorkflowStepRepositoryCustom;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.util.*;

@Repository
public class WorkflowStepRepositoryImpl implements WorkflowStepRepositoryCustom {

    @PersistenceContext
    private EntityManager entityManager;

    private final RepositorySettings repositorySettings;

    public WorkflowStepRepositoryImpl(RepositorySettings repositorySettings) {
        this.repositorySettings = repositorySettings;
    }

    @Override
    public int createMany(List<WorkflowStep> workflowSteps) {
        if (workflowSteps == null || workflowSteps.isEmpty()) return 0;

        int batchSize = repositorySettings.bulkInsertionBatchSize();

        try {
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
    public Optional<WorkflowStep> findWorkflowStepById(UUID workflowId) {
        try {
            return Optional.ofNullable(entityManager.find(WorkflowStep.class, workflowId));
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst retrieving a workflow step by ID",
                "ERROR_RETRIEVING_WORKFLOW_STEP",
                e
            );
        }
    }

    @Override
    public List<WorkflowStep> findWorkflowStepsForWorkflow(UUID workflowId, Pageable pageable) {
        Pageable pagination = pageable == null ? Pageable.unpaged() : pageable;

        try {
            var query = entityManager.createQuery(
               "SELECT step FROM WorkflowStep step " +
                   "WHERE step.workflowId = :workflowId " +
                   "ORDER BY step.stepOrder ASC",
               WorkflowStep.class
            ).setParameter("workflowId", workflowId);

            if (pagination.isPaged()) {
               query.setFirstResult((int) pagination.getOffset())
                    .setMaxResults(pagination.getPageSize());
            }

            return query.getResultList();
        } catch (Exception e) {
            throw new DatabaseException(
               "An error occurred whilst retrieving workflow steps for a workflow",
               "ERROR_RETRIEVING_WORKFLOW_STEPS",
               e
            );
        }
    }

    @Override
    public List<WorkflowStep> updateMany(List<WorkflowStep> updatedWorkflowSteps, UUID workflowId) {
        if (updatedWorkflowSteps == null || updatedWorkflowSteps.isEmpty()) return List.of();

        try {
            int batchSize = repositorySettings.bulkUpdateBatchSize();

            for (int i = 0; i < updatedWorkflowSteps.size(); i++) {
                entityManager.merge(updatedWorkflowSteps.get(i));
                if (i > 0 && i % batchSize == 0) {
                    entityManager.flush();
                    entityManager.clear();
                }
            }
            return updatedWorkflowSteps;
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst updating workflow steps",
                "ERROR_UPDATING_WORKFLOW_STEPS",
                e
            );
        }
    }

    @Override
    public boolean workflowStepExists(UUID workflowId) {
        try {
            Long count = entityManager.createQuery(
                "SELECT COUNT(step) FROM WorkflowStep step WHERE step.workflowId = :workflowId",
                Long.class
            ).setParameter("workflowId", workflowId)
            .getSingleResult();

            return count > 0;
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst checking for the existence of a workflow step",
                "EXISTENCE_CHECK_ERROR",
                e
            );
        }
    }
}
