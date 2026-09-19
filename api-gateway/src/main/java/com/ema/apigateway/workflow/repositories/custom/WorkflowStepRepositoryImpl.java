package com.ema.apigateway.workflow.repositories.custom;

import com.ema.apigateway.config.settings.RepositorySettings;
import com.ema.apigateway.exceptions.ApiException;
import com.ema.apigateway.exceptions.BadRequestException;
import com.ema.apigateway.exceptions.DatabaseException;
import com.ema.apigateway.exceptions.NotFoundException;
import com.ema.apigateway.workflow.entities.WorkflowStep;
import com.ema.apigateway.workflow.repositories.interfaces.WorkflowStepRepositoryCustom;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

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
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void updateMany(List<WorkflowStep> updatedWorkflowSteps) {
        if (updatedWorkflowSteps == null || updatedWorkflowSteps.isEmpty()) return;

        UUID workflowId = updatedWorkflowSteps.get(0).getWorkflowId();

        boolean sameWorkflow = updatedWorkflowSteps.stream()
            .allMatch(step -> Objects.equals(step.getWorkflowId(), workflowId));

        if (!sameWorkflow) {
            throw new BadRequestException(
                "All workflow steps must belong to the same workflow",
                "MIXED_WORKFLOW_IDS_NOT_ALLOWED",
                Map.of("workflowId", workflowId.toString())
            );
        }

        try {
            boolean workflowExists = entityManager.createQuery(
                    "SELECT COUNT(w) > 0 FROM Workflow w WHERE w.id = :workflowId",
                    Boolean.class
                ).setParameter("workflowId", workflowId)
                .getSingleResult();

            if (!workflowExists) {
                throw new NotFoundException(
                    "No workflow found with the provided ID",
                    "WORKFLOW_NOT_FOUND",
                    Map.of("workflowId", workflowId.toString())
                );
            }

            int batchSize = repositorySettings.bulkUpdateBatchSize();

            for (int i = 0; i < updatedWorkflowSteps.size(); i++) {
                entityManager.merge(updatedWorkflowSteps.get(i));
                if (i > 0 && i % batchSize == 0) {
                    entityManager.flush();
                    entityManager.clear();
                }
            }
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst updating workflow steps",
                "ERROR_UPDATING_WORKFLOW_STEPS",
                Map.of("workflowId", workflowId.toString()),
                e
            );
        }
    }
}
