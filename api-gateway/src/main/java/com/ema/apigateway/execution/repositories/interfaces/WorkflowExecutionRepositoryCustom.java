package com.ema.apigateway.execution.repositories.interfaces;

import com.ema.apigateway.execution.entities.WorkflowExecution;
import com.ema.shared.execution.WorkflowExecutionStatus;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.Optional;
import java.util.UUID;

public interface WorkflowExecutionRepositoryCustom {
    WorkflowExecution create(@NotNull WorkflowExecution workflowExecution);

    Optional<WorkflowExecution> findWorkflowExecutionById(@NotNull UUID workflowExecutionId);

    /**
     * Updates the status of a workflow execution. finishedAt is set to the current time for
     * COMPLETED, FAILED and CANCELLED, and cleared for any other status.
     * @param workflowExecutionId The ID of the workflow execution to update.
     * @param status The new status.
     * @return The updated workflow execution.
     */
    WorkflowExecution updateStatus(@NotNull UUID workflowExecutionId, @NotNull WorkflowExecutionStatus status);

    /**
     * Lists all workflow executions for a given workflow, ordered by their start time in
     * descending order (newest first).
     * @param workflowId The ID of the workflow to list executions for.
     * @param pageable The pagination information.
     * @return A page of workflow executions for the given workflow, newest first.
     */
    Page<WorkflowExecution> listWorkflowExecutionsForWorkflow(@NotNull UUID workflowId, @NotNull Pageable pageable);

    /**
     * Checks whether a workflow has an execution that is still PENDING or RUNNING.
     */
    boolean hasActiveExecutionForWorkflow(@NotNull UUID workflowId);
}
