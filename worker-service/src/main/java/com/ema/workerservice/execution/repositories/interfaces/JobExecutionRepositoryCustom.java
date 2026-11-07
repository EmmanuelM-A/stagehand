package com.ema.workerservice.execution.repositories.interfaces;

import com.ema.workerservice.execution.dto.UpdateJobExecution;
import com.ema.workerservice.execution.entities.JobExecution;

import java.util.Optional;
import java.util.UUID;

public interface JobExecutionRepositoryCustom {
    /**
     * Finds a job execution by its ID.
     *
     * @param jobExecutionId The UUID of the job execution to find.
     * @return An Optional containing the found job execution, or empty if not found.
     */
    Optional<JobExecution> findJobExecutionById(UUID jobExecutionId);

    /**
     * Updates a job execution. Only the non-null fields of the update data are applied,
     * and updatedAt is always set to the current time. Must be called within a transaction.
     *
     * @param jobExecutionId The UUID of the job execution to update.
     * @param data The fields to update; null fields are left unchanged.
     * @return The updated job execution.
     */
    JobExecution updateJobExecution(UUID jobExecutionId, UpdateJobExecution data);

    /**
     * Finds the job execution of a workflow execution whose step comes next after the given step order.
     */
    Optional<JobExecution> findNextJobExecution(UUID workflowExecutionId, int afterStepOrder);
}
