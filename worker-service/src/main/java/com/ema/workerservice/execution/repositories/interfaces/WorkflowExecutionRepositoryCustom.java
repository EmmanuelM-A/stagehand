package com.ema.workerservice.execution.repositories.interfaces;

import com.ema.shared.execution.WorkflowExecutionStatus;
import com.ema.workerservice.execution.dto.WorkflowExecutionDetails;
import com.ema.workerservice.execution.entities.WorkflowExecution;

import java.util.Optional;
import java.util.UUID;

public interface WorkflowExecutionRepositoryCustom {
    Optional<WorkflowExecution> findWorkflowExecutionById(UUID workflowExecutionId);

    /**
     * Moves a workflow execution to a new status only if it is still in the expected one, so a cancel
     * recorded by the gateway is never overwritten. finishedAt is set for COMPLETED, FAILED and CANCELLED.
     *
     * @return True if the status was changed.
     */
    boolean transitionStatus(UUID workflowExecutionId, WorkflowExecutionStatus from, WorkflowExecutionStatus to);

    void setReportFile(UUID workflowExecutionId, UUID reportFileId);

    Optional<WorkflowExecutionDetails> findRunOwner(UUID workflowExecutionId);
}
