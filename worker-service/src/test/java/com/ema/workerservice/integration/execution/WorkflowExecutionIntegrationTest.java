package com.ema.workerservice.integration.execution;

import com.ema.shared.execution.JobExecutionStatus;
import com.ema.shared.execution.StepType;
import com.ema.shared.execution.WorkflowExecutionStatus;
import com.ema.shared.messaging.JobMessage;
import com.ema.shared.messaging.JobQueues;
import com.ema.workerservice.config.settings.StorageSettings;
import com.ema.workerservice.execution.entities.JobExecution;
import com.ema.workerservice.steps.handlers.NotifyStepHandler;
import com.ema.workerservice.exceptions.StepFailedException;
import com.ema.workerservice.steps.notify.Notification;
import com.ema.workerservice.steps.notify.RunFailedNotification;
import com.ema.workerservice.support.AbstractIntegrationTest;
import com.ema.workerservice.support.ExecutionFixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import software.amazon.awssdk.services.s3.S3Client;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;

class WorkflowExecutionIntegrationTest extends AbstractIntegrationTest {
    @Autowired
    private RabbitTemplate rabbitTemplate;

    @Autowired
    private AmqpAdmin amqpAdmin;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private S3Client s3Client;

    @Autowired
    private StorageSettings storageSettings;

    private ExecutionFixtures fixtures;

    @BeforeEach
    void setUp() {
        amqpAdmin.purgeQueue(JobQueues.JOB_QUEUE, false);
        amqpAdmin.purgeQueue(JobQueues.DEAD_LETTER_QUEUE, false);
        redisTemplate.delete(redisTemplate.keys("job-lock:*"));
        fixtures = new ExecutionFixtures(jdbcTemplate, jobExecutionRepository, s3Client, storageSettings);
        fixtures.deleteAll();

        // These tests cover the engine, not the CSV work, so the data steps run without input files.
        doNothing().when(validateStepHandler).execute(any());
        doNothing().when(transformStepHandler).execute(any());
    }

    @Test
    void should_run_every_step_in_order_then_complete_the_run() {
        List<JobExecution> jobs = fixtures.givenRun(StepType.VALIDATE, StepType.TRANSFORM, StepType.NOTIFY);
        UUID runId = jobs.get(0).getExecutionId();

        publish(jobs.get(0));

        awaitRunStatus(runId, WorkflowExecutionStatus.COMPLETED, Duration.ofSeconds(20));
        List<JobExecution> finished = jobs.stream().map(fixtures::reload).toList();
        assertThat(finished).allMatch(job -> job.getStatus() == JobExecutionStatus.COMPLETED);
        assertThat(finished.get(1).getStartedAt()).isAfterOrEqualTo(finished.get(0).getFinishedAt());
        assertThat(finished.get(2).getStartedAt()).isAfterOrEqualTo(finished.get(1).getFinishedAt());
        assertThat(fixtures.runFinishedAt(runId)).isNotNull();
        UUID ownerId = fixtures.ownerOf(fixtures.workflowIdOf(runId));
        Mockito.verify(notifier).send(new Notification(
            "user-" + ownerId + "@example.com", "Workflow", runId, NotifyStepHandler.DEFAULT_MESSAGE, false
        ));
    }

    @Test
    void should_not_run_further_steps_once_the_run_is_cancelled() {
        List<JobExecution> jobs = fixtures.givenRun(StepType.VALIDATE, StepType.TRANSFORM, StepType.NOTIFY);
        UUID runId = jobs.get(0).getExecutionId();
        // Keeps the first step RUNNING long enough to cancel the run partway through.
        doAnswer(invocation -> {
            Thread.sleep(1000);
            return null;
        }).when(validateStepHandler).execute(any());

        publish(jobs.get(0));
        awaitJobStatus(jobs.get(0), JobExecutionStatus.RUNNING);
        fixtures.cancelRun(runId);

        // The running step still finishes, since a step can't be stopped partway through.
        awaitJobStatus(jobs.get(0), JobExecutionStatus.COMPLETED);
        await().during(Duration.ofSeconds(3)).atMost(Duration.ofSeconds(4)).until(() ->
            jobs.subList(1, 3).stream().map(fixtures::reload).allMatch(job ->
                job.getStatus() == JobExecutionStatus.CANCELLED && job.getStartedAt() == null
            )
        );
        assertThat(fixtures.runStatus(runId)).isEqualTo(WorkflowExecutionStatus.CANCELLED);
    }

    @Test
    void should_mark_the_job_and_run_failed_and_dead_letter_it_once_retries_run_out() {
        List<JobExecution> jobs = fixtures.givenRun(StepType.VALIDATE, StepType.TRANSFORM, StepType.NOTIFY);
        UUID runId = jobs.get(0).getExecutionId();
        doThrow(new IllegalStateException("boom")).when(transformStepHandler).execute(any());

        publish(jobs.get(0));

        awaitRunStatus(runId, WorkflowExecutionStatus.FAILED, Duration.ofSeconds(30));
        assertThat(fixtures.reload(jobs.get(0)).getStatus()).isEqualTo(JobExecutionStatus.COMPLETED);
        assertThat(fixtures.reload(jobs.get(1)).getStatus()).isEqualTo(JobExecutionStatus.FAILED);
        assertThat(fixtures.reload(jobs.get(2)).getStatus()).isEqualTo(JobExecutionStatus.PENDING);
        assertThat(fixtures.runFinishedAt(runId)).isNotNull();
        assertThat(receiveDeadLettered()).isEqualTo(ExecutionFixtures.messageFor(jobs.get(1)));
    }

    @Test
    void should_email_the_owner_the_failing_step_and_its_real_error_when_the_run_fails() {
        List<JobExecution> jobs = fixtures.givenRun(StepType.VALIDATE, StepType.TRANSFORM, StepType.NOTIFY);
        UUID runId = jobs.get(0).getExecutionId();
        String error = "Operation 1 (filterRows): column 'status' does not exist";
        doThrow(new StepFailedException(error, "TRANSFORM_FAILED")).when(transformStepHandler).execute(any());

        publish(jobs.get(0));

        awaitRunStatus(runId, WorkflowExecutionStatus.FAILED, Duration.ofSeconds(15));
        UUID ownerId = fixtures.ownerOf(fixtures.workflowIdOf(runId));
        Mockito.verify(notifier, timeout(5000)).sendRunFailed(new RunFailedNotification(
            "user-" + ownerId + "@example.com", "Workflow", runId, StepType.TRANSFORM, 2, error
        ));
        Mockito.verify(notifier, never()).send(any());
    }

    @Test
    void should_resume_from_the_failed_step_when_a_failed_run_is_retried() {
        List<JobExecution> jobs = fixtures.givenRun(StepType.VALIDATE, StepType.TRANSFORM, StepType.NOTIFY);
        UUID runId = jobs.get(0).getExecutionId();
        doThrow(new IllegalStateException("boom")).when(transformStepHandler).execute(any());
        publish(jobs.get(0));
        awaitRunStatus(runId, WorkflowExecutionStatus.FAILED, Duration.ofSeconds(30));
        Instant firstStepUpdatedAt = fixtures.reload(jobs.get(0)).getUpdatedAt();

        doNothing().when(transformStepHandler).execute(any());
        fixtures.resetForRetry(jobs.get(1));
        publish(jobs.get(1));

        awaitRunStatus(runId, WorkflowExecutionStatus.COMPLETED, Duration.ofSeconds(20));
        assertThat(fixtures.reload(jobs.get(0)).getUpdatedAt()).isEqualTo(firstStepUpdatedAt);
        assertThat(fixtures.reload(jobs.get(1)).getStatus()).isEqualTo(JobExecutionStatus.COMPLETED);
        assertThat(fixtures.reload(jobs.get(2)).getStatus()).isEqualTo(JobExecutionStatus.COMPLETED);
    }

    private void publish(JobExecution job) {
        rabbitTemplate.convertAndSend(
            JobQueues.JOB_EXCHANGE, JobQueues.JOB_ROUTING_KEY, ExecutionFixtures.messageFor(job)
        );
    }

    private void awaitRunStatus(UUID runId, WorkflowExecutionStatus status, Duration timeout) {
        await().atMost(timeout).until(() -> fixtures.runStatus(runId) == status);
    }

    private void awaitJobStatus(JobExecution job, JobExecutionStatus status) {
        await().atMost(Duration.ofSeconds(15)).until(() -> fixtures.reload(job).getStatus() == status);
    }

    private JobMessage receiveDeadLettered() {
        return await().atMost(Duration.ofSeconds(5)).until(
            () -> rabbitTemplate.receiveAndConvert(
                JobQueues.DEAD_LETTER_QUEUE, new ParameterizedTypeReference<JobMessage>() {}
            ),
            received -> received != null
        );
    }
}
