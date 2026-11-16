package com.ema.workerservice.support;

import com.ema.shared.execution.JobExecutionStatus;
import com.ema.shared.execution.StepType;
import com.ema.shared.execution.WorkflowExecutionStatus;
import com.ema.shared.messaging.JobMessage;
import com.ema.workerservice.execution.entities.JobExecution;
import com.ema.workerservice.execution.repositories.JobExecutionRepository;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Seeds and inspects execution rows for worker tests. The worker never creates workflow steps or runs, so
 * they are inserted with SQL rather than through its read-only entities.
 */
public class ExecutionFixtures {
    private final JdbcTemplate jdbcTemplate;
    private final JobExecutionRepository jobExecutionRepository;

    public ExecutionFixtures(JdbcTemplate jdbcTemplate, JobExecutionRepository jobExecutionRepository) {
        this.jdbcTemplate = jdbcTemplate;
        this.jobExecutionRepository = jobExecutionRepository;
    }

    public void deleteAll() {
        jdbcTemplate.update("DELETE FROM job_executions");
        jdbcTemplate.update("DELETE FROM workflow_executions");
        jdbcTemplate.update("DELETE FROM workflow_steps");
        jdbcTemplate.update("DELETE FROM workflows");
        jdbcTemplate.update("DELETE FROM users");
    }

    /** Creates a workflow and the user who owns it, which steps and runs need for their foreign keys. */
    public UUID givenWorkflow() {
        UUID userId = UUID.randomUUID();
        UUID workflowId = UUID.randomUUID();

        jdbcTemplate.update(
            "INSERT INTO users (id, email, password_hash) VALUES (?, ?, ?)",
            userId, "user-" + userId + "@example.com", "hashed-password"
        );
        jdbcTemplate.update("INSERT INTO workflows (id, user_id, name) VALUES (?, ?, ?)", workflowId, userId, "Workflow");

        return workflowId;
    }

    /**
     * Creates a RUNNING run with one PENDING job per step, as the gateway does when an execution starts.
     *
     * @return The jobs in step order.
     */
    public List<JobExecution> givenRun(StepType... stepTypes) {
        UUID workflowId = givenWorkflow();
        UUID workflowExecutionId = UUID.randomUUID();

        jdbcTemplate.update(
            "INSERT INTO workflow_executions (id, workflow_id, status, started_at) VALUES (?, ?, ?, ?)",
            workflowExecutionId, workflowId, WorkflowExecutionStatus.RUNNING.name(), Timestamp.from(Instant.now())
        );

        List<JobExecution> jobs = new ArrayList<>();
        for (int i = 0; i < stepTypes.length; i++) {
            UUID stepId = givenStep(workflowId, i + 1, stepTypes[i]);
            jobs.add(jobExecutionRepository.save(new JobExecution(workflowExecutionId, stepId)));
        }

        return jobs;
    }

    public UUID givenStep(UUID workflowId, int stepOrder, StepType stepType) {
        UUID stepId = UUID.randomUUID();
        jdbcTemplate.update(
            "INSERT INTO workflow_steps (id, workflow_id, step_order, step_type) VALUES (?, ?, ?, ?)",
            stepId, workflowId, stepOrder, stepType.name()
        );
        return stepId;
    }

    /** Creates a single-step RUNNING run whose only job has the given status. */
    public JobExecution givenJob(JobExecutionStatus status) {
        JobExecution job = givenRun(StepType.VALIDATE).get(0);
        job.setStatus(status);
        return jobExecutionRepository.save(job);
    }

    /** Cancels a run and its pending jobs the same way the gateway's cancel endpoint does. */
    public void cancelRun(UUID workflowExecutionId) {
        jdbcTemplate.update(
            "UPDATE workflow_executions SET status = ?, finished_at = ? WHERE id = ?",
            WorkflowExecutionStatus.CANCELLED.name(), Timestamp.from(Instant.now()), workflowExecutionId
        );
        jdbcTemplate.update(
            "UPDATE job_executions SET status = ? WHERE execution_id = ? AND status = ?",
            JobExecutionStatus.CANCELLED.name(), workflowExecutionId, JobExecutionStatus.PENDING.name()
        );
    }

    /** Resets a failed job and its run the same way the gateway's retry endpoint does. */
    public void resetForRetry(JobExecution failedJob) {
        jdbcTemplate.update(
            "UPDATE job_executions SET status = ?, attempt_count = 0, last_error = NULL, " +
                "started_at = NULL, finished_at = NULL WHERE id = ?",
            JobExecutionStatus.PENDING.name(), failedJob.getId()
        );
        jdbcTemplate.update(
            "UPDATE workflow_executions SET status = ?, finished_at = NULL WHERE id = ?",
            WorkflowExecutionStatus.RUNNING.name(), failedJob.getExecutionId()
        );
    }

    public WorkflowExecutionStatus runStatus(UUID workflowExecutionId) {
        String status = jdbcTemplate.queryForObject(
            "SELECT status FROM workflow_executions WHERE id = ?", String.class, workflowExecutionId
        );
        return WorkflowExecutionStatus.valueOf(status);
    }

    public UUID workflowIdOf(UUID workflowExecutionId) {
        return jdbcTemplate.queryForObject(
            "SELECT workflow_id FROM workflow_executions WHERE id = ?", UUID.class, workflowExecutionId
        );
    }

    public Instant runFinishedAt(UUID workflowExecutionId) {
        Timestamp finishedAt = jdbcTemplate.queryForObject(
            "SELECT finished_at FROM workflow_executions WHERE id = ?", Timestamp.class, workflowExecutionId
        );
        return finishedAt == null ? null : finishedAt.toInstant();
    }

    public JobExecution reload(JobExecution job) {
        return jobExecutionRepository.findById(job.getId()).orElseThrow();
    }

    public static JobMessage messageFor(JobExecution job) {
        return new JobMessage(job.getId(), job.getExecutionId(), job.getStepId());
    }
}
