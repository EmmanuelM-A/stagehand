package com.ema.workerservice.execution.repositories.custom;

import com.ema.shared.execution.JobExecutionStatus;
import com.ema.workerservice.exceptions.DatabaseException;
import com.ema.workerservice.execution.dto.UpdateJobExecution;
import com.ema.workerservice.execution.entities.JobExecution;
import com.ema.workerservice.execution.repositories.interfaces.JobExecutionRepositoryCustom;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Repository
public class JobExecutionRepositoryImpl implements JobExecutionRepositoryCustom {
    private static final Set<JobExecutionStatus> FINISHED_STATUSES = Set.of(
        JobExecutionStatus.COMPLETED,
        JobExecutionStatus.FAILED,
        JobExecutionStatus.CANCELLED
    );

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public Optional<JobExecution> findJobExecutionById(UUID jobExecutionId) {
        try {
            JobExecution jobExecution = entityManager.find(JobExecution.class, jobExecutionId);
            return Optional.ofNullable(jobExecution);
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst retrieving the job execution",
                "JOB_EXECUTION_RETRIEVE_ERROR",
                e
            );
        }
    }

    @Override
    public JobExecution updateJobExecution(UUID jobExecutionId, UpdateJobExecution data) {
        try {
            JobExecution jobExecution = entityManager.find(JobExecution.class, jobExecutionId);

            if (data.newStatus() != null) {
                jobExecution.setStatus(data.newStatus());
                applyTimings(jobExecution, data.newStatus());
            }

            if (data.newAttemptCount() != null) {
                jobExecution.setAttemptCount(data.newAttemptCount());
            }

            if (data.newLastError() != null) {
                jobExecution.setLastError(data.newLastError());
            }

            jobExecution.setUpdatedAt(Instant.now());

            entityManager.flush();

            return jobExecution;
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst updating the job execution",
                "JOB_EXECUTION_UPDATE_ERROR",
                e
            );
        }
    }

    @Override
    public Optional<JobExecution> findNextJobExecution(UUID workflowExecutionId, int afterStepOrder) {
        try {
            return entityManager.createQuery(
                    "SELECT job FROM JobExecution job, WorkflowStep step " +
                        "WHERE step.id = job.stepId " +
                        "AND job.executionId = :workflowExecutionId " +
                        "AND step.stepOrder > :afterStepOrder " +
                        "ORDER BY step.stepOrder ASC",
                    JobExecution.class
                )
                .setParameter("workflowExecutionId", workflowExecutionId)
                .setParameter("afterStepOrder", afterStepOrder)
                .setMaxResults(1)
                .getResultStream()
                .findFirst();
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst finding the next job execution",
                "JOB_EXECUTION_RETRIEVE_ERROR",
                e
            );
        }
    }

    private void applyTimings(JobExecution jobExecution, JobExecutionStatus status) {
        if (status == JobExecutionStatus.RUNNING) {
            jobExecution.setStartedAt(Instant.now());
            jobExecution.setFinishedAt(null);
        } else if (FINISHED_STATUSES.contains(status)) {
            jobExecution.setFinishedAt(Instant.now());
        }
    }
}
