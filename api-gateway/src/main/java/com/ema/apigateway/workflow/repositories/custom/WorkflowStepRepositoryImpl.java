package com.ema.apigateway.workflow.repositories.custom;

import com.ema.apigateway.config.settings.RepositorySettings;
import com.ema.apigateway.exceptions.DatabaseException;
import com.ema.apigateway.workflow.entities.WorkflowStep;
import com.ema.apigateway.workflow.repositories.interfaces.WorkflowStepRepositoryCustom;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;
import org.springframework.validation.annotation.Validated;

import java.time.Instant;
import java.util.*;

@Repository
@Validated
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
                if ((i + 1) % batchSize == 0) {
                    entityManager.flush();
                    entityManager.clear();
                }
            }
            entityManager.flush();
            entityManager.clear();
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
    public Page<WorkflowStep> listWorkflowStepsForWorkflow(
        UUID workflowId,
        Pageable pageable
    ) {
        try {
            List<WorkflowStep> steps = entityManager.createQuery(
               "SELECT step FROM WorkflowStep step " +
                   "WHERE step.workflowId = :workflowId " +
                   "AND step.archivedAt IS NULL " +
                   "ORDER BY step.stepOrder ASC",
               WorkflowStep.class
            )
            .setParameter("workflowId", workflowId)
            .setFirstResult((int) pageable.getOffset())
            .setMaxResults(pageable.getPageSize())
            .getResultList();


            Long total = entityManager.createQuery(
                "SELECT COUNT(steps) FROM WorkflowStep steps " +
                "WHERE steps.workflowId = :workflowId " +
                "AND steps.archivedAt IS NULL",
                Long.class
            )
            .setParameter("workflowId", workflowId)
            .getSingleResult();

            return new PageImpl<>(steps, pageable, total);
        } catch (Exception e) {
            throw new DatabaseException(
               "An error occurred whilst retrieving workflow steps for a workflow",
               "ERROR_RETRIEVING_WORKFLOW_STEPS",
               e
            );
        }
    }

    @Override
    public List<WorkflowStep> listWorkflowStepsForWorkflow(UUID workflowId) {
        try {
            return entityManager.createQuery(
                "SELECT step FROM WorkflowStep step " +
                "WHERE step.workflowId = :workflowId " +
                "AND step.archivedAt IS NULL " +
                "ORDER BY step.stepOrder ASC",
                WorkflowStep.class
            )
            .setParameter("workflowId", workflowId)
            .getResultList();
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst retrieving all workflow steps for a workflow",
                "ERROR_RETRIEVING_WORKFLOW_STEPS",
                e
            );
        }
    }

    @Override
    public List<WorkflowStep> findWorkflowStepsByIds(Collection<UUID> stepIds) {
        if (stepIds == null || stepIds.isEmpty()) return List.of();

        try {
            return entityManager.createQuery(
                "SELECT step FROM WorkflowStep step WHERE step.id IN :stepIds",
                WorkflowStep.class
            )
            .setParameter("stepIds", stepIds)
            .getResultList();
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst retrieving workflow steps by ID",
                "ERROR_RETRIEVING_WORKFLOW_STEPS",
                e
            );
        }
    }

    @Override
    public int archiveWorkflowSteps(Collection<UUID> stepIds, Instant archivedAt) {
        if (stepIds == null || stepIds.isEmpty()) return 0;

        try {
            return entityManager.createQuery(
                "UPDATE WorkflowStep step SET step.archivedAt = :archivedAt " +
                "WHERE step.id IN :stepIds AND step.archivedAt IS NULL"
            )
            .setParameter("archivedAt", archivedAt)
            .setParameter("stepIds", stepIds)
            .executeUpdate();
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst archiving workflow steps",
                "ERROR_ARCHIVING_WORKFLOW_STEPS",
                e
            );
        }
    }

    @Override
    public List<WorkflowStep> updateMany(List<WorkflowStep> updatedWorkflowSteps, UUID workflowId) {
        if (updatedWorkflowSteps == null || updatedWorkflowSteps.isEmpty()) return List.of();

        try {
            int batchSize = repositorySettings.bulkUpdateBatchSize();

            List<WorkflowStep> updatedSteps = new ArrayList<>();

            for (int i = 0; i < updatedWorkflowSteps.size(); i++) {
                WorkflowStep updatedStep = entityManager.merge(updatedWorkflowSteps.get(i));
                updatedSteps.add(updatedStep);
                if ((i + 1) % batchSize == 0) {
                    entityManager.flush();
                    entityManager.clear();
                }
            }
            entityManager.flush();
            entityManager.clear();
            return updatedSteps;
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
                "SELECT COUNT(step) FROM WorkflowStep step WHERE step.workflowId = :workflowId AND step.archivedAt IS NULL",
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

    @Override
    public void deleteWorkflowStepsForWorkflow(UUID workflowId) {
        try {
            entityManager.createQuery(
                "DELETE FROM WorkflowStep step WHERE step.workflowId = :workflowId"
            ).setParameter("workflowId", workflowId)
            .executeUpdate();
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst deleting workflow steps",
                "ERROR_DELETING_WORKFLOW_STEPS",
                e
            );
        }
    }
}
