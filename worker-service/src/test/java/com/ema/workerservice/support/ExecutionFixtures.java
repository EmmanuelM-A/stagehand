package com.ema.workerservice.support;

import com.ema.shared.execution.JobExecutionStatus;
import com.ema.shared.execution.StepType;
import com.ema.shared.execution.WorkflowExecutionStatus;
import com.ema.shared.messaging.JobMessage;
import com.ema.workerservice.config.settings.StorageSettings;
import com.ema.workerservice.execution.entities.JobExecution;
import com.ema.workerservice.execution.repositories.JobExecutionRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.S3Object;

import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Seeds and inspects execution rows for worker tests. The worker never creates workflow steps or runs, so
 * they are inserted with SQL rather than through its read-only entities.
 */
public class ExecutionFixtures {
    private final JdbcTemplate jdbcTemplate;
    private final JobExecutionRepository jobExecutionRepository;
    private final S3Client s3Client;
    private final StorageSettings storageSettings;

    public ExecutionFixtures(
        JdbcTemplate jdbcTemplate,
        JobExecutionRepository jobExecutionRepository,
        S3Client s3Client,
        StorageSettings storageSettings
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.jobExecutionRepository = jobExecutionRepository;
        this.s3Client = s3Client;
        this.storageSettings = storageSettings;
    }

    public void deleteAll() {
        jdbcTemplate.update("DELETE FROM job_executions");
        jdbcTemplate.update("DELETE FROM workflow_executions");
        jdbcTemplate.update("DELETE FROM file_metadata");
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
        List<Map.Entry<StepType, String>> steps = Arrays.stream(stepTypes)
            .map(stepType -> Map.entry(stepType, "{}"))
            .toList();

        return givenRun(givenWorkflow(), null, steps);
    }

    /**
     * Uploads the CSV as the workflow owner's input file, then creates a run on it with the given step types
     * and JSON configs.
     *
     * @return The jobs in step order.
     */
    public List<JobExecution> givenRunWithInput(String csv, List<Map.Entry<StepType, String>> steps) {
        UUID workflowId = givenWorkflow();
        UUID inputFileId = givenInputFile(ownerOf(workflowId), csv);

        return givenRun(workflowId, inputFileId, steps);
    }

    private List<JobExecution> givenRun(UUID workflowId, UUID inputFileId, List<Map.Entry<StepType, String>> steps) {
        UUID workflowExecutionId = UUID.randomUUID();

        jdbcTemplate.update(
            "INSERT INTO workflow_executions (id, workflow_id, status, started_at, input_file_id) VALUES (?, ?, ?, ?, ?)",
            workflowExecutionId, workflowId, WorkflowExecutionStatus.RUNNING.name(), Timestamp.from(Instant.now()),
            inputFileId
        );

        List<JobExecution> jobs = new ArrayList<>();
        for (int i = 0; i < steps.size(); i++) {
            UUID stepId = givenStep(workflowId, i + 1, steps.get(i).getKey(), steps.get(i).getValue());
            jobs.add(jobExecutionRepository.save(new JobExecution(workflowExecutionId, stepId)));
        }

        return jobs;
    }

    /** Puts the CSV in storage and records it as the user's upload, as the gateway's upload endpoint does. */
    public UUID givenInputFile(UUID userId, String csv) {
        UUID fileId = UUID.randomUUID();
        String storageKey = "uploads/" + userId + "/" + fileId + ".csv";

        s3Client.putObject(
            builder -> builder.bucket(storageSettings.bucket()).key(storageKey).contentType("text/csv"),
            RequestBody.fromString(csv, StandardCharsets.UTF_8)
        );
        jdbcTemplate.update(
            "INSERT INTO file_metadata (id, user_id, storage_key, original_filename, content_type) VALUES (?, ?, ?, ?, ?)",
            fileId, userId, storageKey, "input.csv", "text/csv"
        );

        return fileId;
    }

    public UUID givenStep(UUID workflowId, int stepOrder, StepType stepType) {
        return givenStep(workflowId, stepOrder, stepType, "{}");
    }

    public UUID givenStep(UUID workflowId, int stepOrder, StepType stepType, String config) {
        UUID stepId = UUID.randomUUID();
        jdbcTemplate.update(
            "INSERT INTO workflow_steps (id, workflow_id, step_order, step_type, config) VALUES (?, ?, ?, ?, ?::jsonb)",
            stepId, workflowId, stepOrder, stepType.name(), config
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

    public UUID ownerOf(UUID workflowId) {
        return jdbcTemplate.queryForObject("SELECT user_id FROM workflows WHERE id = ?", UUID.class, workflowId);
    }

    public UUID reportFileIdOf(UUID workflowExecutionId) {
        return jdbcTemplate.queryForObject(
            "SELECT report_file_id FROM workflow_executions WHERE id = ?", UUID.class, workflowExecutionId
        );
    }

    public UUID fileOwnerOf(UUID fileId) {
        return jdbcTemplate.queryForObject("SELECT user_id FROM file_metadata WHERE id = ?", UUID.class, fileId);
    }

    public String fileStorageKeyOf(UUID fileId) {
        return jdbcTemplate.queryForObject("SELECT storage_key FROM file_metadata WHERE id = ?", String.class, fileId);
    }

    public int countFilesWithKey(String storageKey) {
        Integer count = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM file_metadata WHERE storage_key = ?", Integer.class, storageKey
        );
        return count == null ? 0 : count;
    }

    public String readObject(String key) {
        return s3Client.getObjectAsBytes(builder -> builder.bucket(storageSettings.bucket()).key(key))
            .asString(StandardCharsets.UTF_8);
    }

    public List<String> listObjectKeys(String prefix) {
        return s3Client.listObjectsV2(builder -> builder.bucket(storageSettings.bucket()).prefix(prefix))
            .contents().stream()
            .map(S3Object::key)
            .toList();
    }

    public JobExecution reload(JobExecution job) {
        return jobExecutionRepository.findById(job.getId()).orElseThrow();
    }

    public static JobMessage messageFor(JobExecution job) {
        return new JobMessage(job.getId(), job.getExecutionId(), job.getStepId());
    }
}
