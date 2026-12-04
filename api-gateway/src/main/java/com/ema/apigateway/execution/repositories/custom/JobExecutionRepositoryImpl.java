package com.ema.apigateway.execution.repositories.custom;

import com.ema.apigateway.config.settings.RepositorySettings;
import com.ema.apigateway.exceptions.DatabaseException;
import com.ema.apigateway.execution.entities.JobExecution;
import com.ema.shared.execution.JobExecutionStatus;
import com.ema.apigateway.execution.repositories.interfaces.JobExecutionRepositoryCustom;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.PersistenceException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;
import org.springframework.validation.annotation.Validated;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
@Validated
public class JobExecutionRepositoryImpl implements JobExecutionRepositoryCustom {
    // Job executions have no step_order of their own, so ordering joins to the step each one runs.
    private static final String ORDERED_BY_STEP_QUERY =
        "SELECT job FROM JobExecution job, WorkflowStep step " +
            "WHERE step.id = job.stepId " +
            "AND job.executionId = :workflowExecutionId ";

    @PersistenceContext
    private EntityManager entityManager;

    private final RepositorySettings repositorySettings;

    public JobExecutionRepositoryImpl(RepositorySettings repositorySettings) {
        this.repositorySettings = repositorySettings;
    }

    @Override
    public int createMany(List<JobExecution> jobExecutions) {
        int batchSize = repositorySettings.bulkInsertionBatchSize();

        try {
            for (int i = 0; i < jobExecutions.size(); i++) {
                entityManager.persist(jobExecutions.get(i));
                if ((i + 1) % batchSize == 0) {
                    entityManager.flush();
                    entityManager.clear();
                }
            }
            entityManager.flush();
            entityManager.clear();
            return jobExecutions.size();
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst creating job executions",
                "ERROR_CREATING_JOB_EXECUTIONS",
                e
            );
        }
    }

    @Override
    public Page<JobExecution> listJobExecutionsForWorkflowExecution(UUID workflowExecutionId, Pageable pageable) {
        try {
            List<JobExecution> jobExecutions = entityManager.createQuery(
                    ORDERED_BY_STEP_QUERY + "ORDER BY step.stepOrder ASC",
                    JobExecution.class
                )
                .setParameter("workflowExecutionId", workflowExecutionId)
                .setFirstResult((int) pageable.getOffset())
                .setMaxResults(pageable.getPageSize())
                .getResultList();

            Long total = entityManager.createQuery(
                    "SELECT COUNT(job) FROM JobExecution job WHERE job.executionId = :workflowExecutionId",
                    Long.class
                )
                .setParameter("workflowExecutionId", workflowExecutionId)
                .getSingleResult();

            return new PageImpl<>(jobExecutions, pageable, total);
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst listing job executions for a workflow execution",
                "ERROR_FETCHING_JOB_EXECUTIONS",
                e
            );
        }
    }

    @Override
    public List<JobExecution> listJobExecutionsForWorkflowExecution(UUID workflowExecutionId) {
        try {
            return entityManager.createQuery(
                    ORDERED_BY_STEP_QUERY + "ORDER BY step.stepOrder ASC",
                    JobExecution.class
                )
                .setParameter("workflowExecutionId", workflowExecutionId)
                .getResultList();
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst listing job executions for a workflow execution",
                "ERROR_FETCHING_JOB_EXECUTIONS",
                e
            );
        }
    }

    @Override
    public Optional<JobExecution> findFirstJobExecutionByStatus(UUID workflowExecutionId, JobExecutionStatus status) {
        try {
            return entityManager.createQuery(
                    ORDERED_BY_STEP_QUERY + "AND job.status = :status ORDER BY step.stepOrder ASC",
                    JobExecution.class
                )
                .setParameter("workflowExecutionId", workflowExecutionId)
                .setParameter("status", status)
                .setMaxResults(1)
                .getResultStream()
                .findFirst();
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst finding a job execution by status",
                "ERROR_FETCHING_JOB_EXECUTION",
                e
            );
        }
    }

    @Override
    public boolean resetJobExecution(UUID jobExecutionId) {
        try {
            int updated = entityManager.createQuery(
                    "UPDATE JobExecution job " +
                        "SET job.status = :status, job.attemptCount = 0, job.lastError = NULL, " +
                        "job.startedAt = NULL, job.finishedAt = NULL " +
                        "WHERE job.id = :jobExecutionId"
                )
                .setParameter("status", JobExecutionStatus.PENDING)
                .setParameter("jobExecutionId", jobExecutionId)
                .executeUpdate();

            return updated > 0;
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst resetting a job execution",
                "JOB_EXECUTION_RESET_ERROR",
                e
            );
        }
    }

    @Override
    public int cancelPendingJobExecutions(UUID workflowExecutionId) {
        try {
            return entityManager.createQuery(
                    "UPDATE JobExecution job SET job.status = :cancelled " +
                        "WHERE job.executionId = :workflowExecutionId AND job.status = :pending"
                )
                .setParameter("cancelled", JobExecutionStatus.CANCELLED)
                .setParameter("pending", JobExecutionStatus.PENDING)
                .setParameter("workflowExecutionId", workflowExecutionId)
                .executeUpdate();
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst cancelling pending job executions",
                "JOB_EXECUTION_CANCEL_ERROR",
                e
            );
        }
    }
}
