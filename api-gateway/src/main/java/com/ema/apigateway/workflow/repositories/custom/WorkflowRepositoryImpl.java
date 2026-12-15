package com.ema.apigateway.workflow.repositories.custom;

import com.ema.apigateway.exceptions.ApiException;
import com.ema.apigateway.exceptions.ConflictException;
import com.ema.apigateway.exceptions.DatabaseException;
import com.ema.apigateway.workflow.entities.Workflow;
import com.ema.apigateway.workflow.repositories.interfaces.WorkflowRepositoryCustom;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.List;

import java.util.Optional;
import java.util.UUID;

@Repository
@Validated
public class WorkflowRepositoryImpl implements WorkflowRepositoryCustom {
    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public Workflow create(Workflow workflow) {
        try {
            entityManager.persist(workflow);
            entityManager.flush();
            return workflow;
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst creating a workflow",
                "WORKFLOW_CREATION_ERROR",
                e
            );
        }
    }

    @Override
    public Optional<Workflow> findWorkflowById(UUID workflowId) {
        try {
            Workflow workflow = entityManager.find(Workflow.class, workflowId);
            if (workflow != null) {
                entityManager.detach(workflow);
            }
            return Optional.ofNullable(workflow);
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst retrieving a workflow by ID",
                "ERROR_FETCHING_WORKFLOW",
                e
            );
        }
    }

    @Override
    public Page<Workflow> listWorkflowsForUser(UUID userId, Pageable pageable) {
        try {
            List<Workflow> workflows = entityManager.createQuery(
                    "SELECT workflow FROM Workflow workflow " +
                        "WHERE workflow.userId = :userId " +
                        "ORDER BY workflow.createdAt DESC, workflow.id", Workflow.class
                )
                .setParameter("userId", userId)
                .setFirstResult((int) pageable.getOffset())
                .setMaxResults(pageable.getPageSize())
                .getResultList();

            Long total = entityManager.createQuery(
                    "SELECT COUNT(workflow) FROM Workflow workflow " +
                        "WHERE workflow.userId = :userId", Long.class
                )
                .setParameter("userId", userId)
                .getSingleResult();

            return new PageImpl<>(workflows, pageable, total);
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst listing workflows for a user",
                "ERROR_FETCHING_WORKFLOWS",
                e
            );
        }
    }

    @Override
    public boolean deleteWorkflowById(UUID workflowId) {
        try {
            int deleted = entityManager.createQuery(
                    "DELETE FROM Workflow workflow " +
                        "WHERE workflow.id = :workflowId"
                ).setParameter("workflowId", workflowId)
                .executeUpdate();

            return deleted > 0;
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst deleting a workflow",
                "WORKFLOW_DELETION_ERROR",
                e
            );
        }
    }

    @Override
    @Transactional
    public Workflow updateWorkflow(Workflow workflow, UUID userId) {
        try {
            int updated = entityManager.createQuery(
                    "UPDATE Workflow workflow " +
                        "SET workflow.name = :name, workflow.stepsArchivedAt = :stepsArchivedAt, " +
                        "workflow.version = workflow.version + 1 " +
                        "WHERE workflow.id = :workflowId " +
                        "AND workflow.userId = :userId " +
                        "AND workflow.version = :version"
                ).setParameter("name", workflow.getName())
                .setParameter("stepsArchivedAt", workflow.getStepsArchivedAt())
                .setParameter("workflowId", workflow.getId())
                .setParameter("userId", userId)
                .setParameter("version", workflow.getVersion())
                .executeUpdate();

            if (updated == 0) {
                throw new ConflictException(
                    "Workflow update failed due field mismatch or workflow not found",
                    "WORKFLOW_UPDATE_CONFLICT"
                );
            }

            Workflow updatedWorkflow = entityManager.find(Workflow.class, workflow.getId());

            if (updatedWorkflow == null) {
                throw new DatabaseException(
                    "Workflow update failed, workflow not found after update",
                    "WORKFLOW_UPDATE_NOT_FOUND"
                );
            }

            return updatedWorkflow;
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst updating a workflow",
                "WORKFLOW_UPDATE_ERROR",
                e
            );
        }
    }

    @Override
    public boolean workflowExists(UUID workflowId) {
        try {
            Long count = entityManager.createQuery(
                    "SELECT COUNT(workflow) FROM Workflow workflow WHERE workflow.id = :workflowId", Long.class
                ).setParameter("workflowId", workflowId)
                .getSingleResult();

            return count > 0;
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst checking if a workflow exists",
                "WORKFLOW_EXISTENCE_CHECK_ERROR",
                e
            );
        }
    }
}
