package com.ema.apigateway.execution.repositories.custom;

import com.ema.apigateway.exceptions.ApiException;
import com.ema.apigateway.exceptions.DatabaseException;
import com.ema.apigateway.exceptions.NotFoundException;
import com.ema.apigateway.execution.entities.WorkflowExecution;
import com.ema.apigateway.execution.repositories.interfaces.WorkflowExecutionRepositoryCustom;
import com.ema.shared.execution.WorkflowExecutionStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;
import org.springframework.validation.annotation.Validated;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Repository
@Validated
public class WorkflowExecutionRepositoryImpl implements WorkflowExecutionRepositoryCustom {
    private static final Set<WorkflowExecutionStatus> FINISHED_STATUSES = Set.of(
        WorkflowExecutionStatus.COMPLETED,
        WorkflowExecutionStatus.FAILED,
        WorkflowExecutionStatus.CANCELLED
    );
    private static final Set<WorkflowExecutionStatus> ACTIVE_STATUSES = Set.of(
        WorkflowExecutionStatus.PENDING,
        WorkflowExecutionStatus.RUNNING
    );

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public WorkflowExecution create(WorkflowExecution workflowExecution) {
        try {
            entityManager.persist(workflowExecution);
            entityManager.flush();
            return workflowExecution;
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst creating a workflow execution",
                "WORKFLOW_EXECUTION_CREATION_ERROR",
                e
            );
        }
    }

    @Override
    public Optional<WorkflowExecution> findWorkflowExecutionById(UUID workflowExecutionId) {
        try {
            return Optional.ofNullable(entityManager.find(WorkflowExecution.class, workflowExecutionId));
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst retrieving a workflow execution by ID",
                "ERROR_FETCHING_WORKFLOW_EXECUTION",
                e
            );
        }
    }

    @Override
    public WorkflowExecution updateStatus(UUID workflowExecutionId, WorkflowExecutionStatus status) {
        try {
            WorkflowExecution workflowExecution = entityManager.find(WorkflowExecution.class, workflowExecutionId);

            if (workflowExecution == null) {
                throw new NotFoundException(
                    "The workflow execution with the provided ID does not exist",
                    "WORKFLOW_EXECUTION_NOT_FOUND"
                );
            }

            workflowExecution.setStatus(status);
            workflowExecution.setFinishedAt(FINISHED_STATUSES.contains(status) ? Instant.now() : null);

            entityManager.flush();

            return workflowExecution;
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst updating a workflow execution status",
                "WORKFLOW_EXECUTION_UPDATE_ERROR",
                e
            );
        }
    }

    @Override
    public Page<WorkflowExecution> listWorkflowExecutionsForWorkflow(UUID workflowId, Pageable pageable) {
        try {
            List<WorkflowExecution> executions = entityManager.createQuery(
                    "SELECT execution FROM WorkflowExecution execution " +
                        "WHERE execution.workflowId = :workflowId " +
                        "ORDER BY execution.startedAt DESC",
                    WorkflowExecution.class
                )
                .setParameter("workflowId", workflowId)
                .setFirstResult((int) pageable.getOffset())
                .setMaxResults(pageable.getPageSize())
                .getResultList();

            Long total = entityManager.createQuery(
                    "SELECT COUNT(execution) FROM WorkflowExecution execution " +
                        "WHERE execution.workflowId = :workflowId",
                    Long.class
                )
                .setParameter("workflowId", workflowId)
                .getSingleResult();

            return new PageImpl<>(executions, pageable, total);
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst listing workflow executions for a workflow",
                "ERROR_FETCHING_WORKFLOW_EXECUTIONS",
                e
            );
        }
    }

    @Override
    public boolean hasActiveExecutionForWorkflow(UUID workflowId) {
        try {
            Long count = entityManager.createQuery(
                    "SELECT COUNT(execution) FROM WorkflowExecution execution " +
                        "WHERE execution.workflowId = :workflowId " +
                        "AND execution.status IN :activeStatuses",
                    Long.class
                )
                .setParameter("workflowId", workflowId)
                .setParameter("activeStatuses", ACTIVE_STATUSES)
                .getSingleResult();

            return count > 0;
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst checking for active workflow executions",
                "WORKFLOW_EXECUTION_EXISTENCE_CHECK_ERROR",
                e
            );
        }
    }
}
