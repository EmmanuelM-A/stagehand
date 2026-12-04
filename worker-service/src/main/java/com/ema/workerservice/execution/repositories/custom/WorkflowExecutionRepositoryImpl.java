package com.ema.workerservice.execution.repositories.custom;

import com.ema.shared.execution.WorkflowExecutionStatus;
import com.ema.workerservice.exceptions.DatabaseException;
import com.ema.workerservice.execution.dto.WorkflowExecutionDetails;
import com.ema.workerservice.execution.entities.WorkflowExecution;
import com.ema.workerservice.execution.repositories.interfaces.WorkflowExecutionRepositoryCustom;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Tuple;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Repository
public class WorkflowExecutionRepositoryImpl implements WorkflowExecutionRepositoryCustom {
    private static final Set<WorkflowExecutionStatus> FINISHED_STATUSES = Set.of(
        WorkflowExecutionStatus.COMPLETED,
        WorkflowExecutionStatus.FAILED,
        WorkflowExecutionStatus.CANCELLED
    );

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

    @Override
    public boolean transitionStatus(
        UUID workflowExecutionId,
        WorkflowExecutionStatus from,
        WorkflowExecutionStatus to
    ) {
        try {
            int updated = entityManager.createQuery(
                    "UPDATE WorkflowExecution execution " +
                        "SET execution.status = :to, execution.finishedAt = :finishedAt " +
                        "WHERE execution.id = :workflowExecutionId AND execution.status = :from"
                )
                .setParameter("to", to)
                .setParameter("finishedAt", FINISHED_STATUSES.contains(to) ? Instant.now() : null)
                .setParameter("workflowExecutionId", workflowExecutionId)
                .setParameter("from", from)
                .executeUpdate();

            return updated > 0;
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst updating the workflow execution status",
                "WORKFLOW_EXECUTION_UPDATE_ERROR",
                e
            );
        }
    }

    @Override
    public void setReportFile(UUID workflowExecutionId, UUID reportFileId) {
        try {
            entityManager.createQuery(
                "UPDATE WorkflowExecution execution " +
                    "SET execution.reportFileId = :reportFileId " +
                    "WHERE execution.id = :workflowExecutionId"
                )
                .setParameter("reportFileId", reportFileId)
                .setParameter("workflowExecutionId", workflowExecutionId)
                .executeUpdate();
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst setting the report file for the workflow execution",
                "WORKFLOW_EXECUTION_UPDATE_ERROR",
                e
            );
        }
    }

    @Override
    public Optional<WorkflowExecutionDetails> findRunOwner(UUID workflowExecutionId) {
        try {
            return entityManager.createNativeQuery(
                    "SELECT u.id AS owner_id, u.email AS owner_email, w.name AS workflow_name " +
                        "FROM workflow_executions we " +
                        "JOIN workflows w ON w.id = we.workflow_id " +
                        "JOIN users u ON u.id = w.user_id " +
                        "WHERE we.id = :workflowExecutionId",
                    Tuple.class
                )
                .setParameter("workflowExecutionId", workflowExecutionId)
                .getResultList()
                .stream()
                .findFirst()
                .map(result -> {
                    Tuple row = (Tuple) result;

                    return new WorkflowExecutionDetails(
                        row.get("owner_id", UUID.class),
                        row.get("owner_email", String.class),
                        row.get("workflow_name", String.class)
                    );
                });
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst retrieving the details of the workflow execution",
                "WORKFLOW_EXECUTION_DETAILS_RETRIEVE_ERROR",
                e
            );
        }
    }
}
