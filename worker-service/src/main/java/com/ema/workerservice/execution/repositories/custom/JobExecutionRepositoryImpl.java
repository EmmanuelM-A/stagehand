package com.ema.workerservice.execution.repositories.custom;

import com.ema.workerservice.exceptions.DatabaseException;
import com.ema.workerservice.execution.dto.UpdateJobExecution;
import com.ema.workerservice.execution.entities.JobExecution;
import com.ema.workerservice.execution.repositories.interfaces.JobExecutionRepositoryCustom;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Repository
public class JobExecutionRepositoryImpl implements JobExecutionRepositoryCustom {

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
}
