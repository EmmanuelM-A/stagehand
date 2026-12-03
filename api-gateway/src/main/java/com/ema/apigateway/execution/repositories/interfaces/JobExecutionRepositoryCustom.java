package com.ema.apigateway.execution.repositories.interfaces;

import com.ema.apigateway.execution.entities.JobExecution;
import com.ema.shared.execution.JobExecutionStatus;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface JobExecutionRepositoryCustom {
    int createMany(@NotEmpty List<JobExecution> jobExecutions);

    /**
     * Lists all job executions for a given workflow execution, ordered by each job execution's
     * step order in the workflow.
     * @param workflowExecutionId The ID of the workflow execution to list job executions for.
     * @param pageable The pagination information.
     * @return A page of job executions for the given workflow execution, ordered by step order.
     */
    Page<JobExecution> listJobExecutionsForWorkflowExecution(@NotNull UUID workflowExecutionId, @NotNull Pageable pageable);

    List<JobExecution> listJobExecutionsForWorkflowExecution(@NotNull UUID workflowExecutionId);

    /**
     * Finds the job execution with the given status that comes first in step order.
     */
    Optional<JobExecution> findFirstJobExecutionByStatus(@NotNull UUID workflowExecutionId, @NotNull JobExecutionStatus status);

    /**
     * Puts a job execution back to PENDING with no attempts, error or timings, so it can be run again.
     * @return True if the job execution was found and reset.
     */
    boolean resetJobExecution(@NotNull UUID jobExecutionId);

    /**
     * Marks every PENDING job execution of a workflow execution as CANCELLED.
     * @return The number of job executions canceled.
     */
    int cancelPendingJobExecutions(@NotNull UUID workflowExecutionId);
}
