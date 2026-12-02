package com.ema.workerservice.integration.consumer;

import com.ema.shared.execution.JobExecutionStatus;
import com.ema.shared.execution.StepType;
import com.ema.shared.execution.WorkflowExecutionStatus;
import com.ema.shared.messaging.JobMessage;
import com.ema.shared.messaging.JobQueues;
import com.ema.workerservice.config.settings.StorageSettings;
import com.ema.workerservice.exceptions.StepFailedException;
import com.ema.workerservice.execution.dto.UpdateJobExecution;
import com.ema.workerservice.execution.entities.JobExecution;
import com.ema.workerservice.support.AbstractIntegrationTest;
import com.ema.workerservice.support.ExecutionFixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import software.amazon.awssdk.services.s3.S3Client;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class JobConsumerIntegrationTest extends AbstractIntegrationTest {
    private static final Duration STALE_LOCK_TTL = Duration.ofSeconds(3);
    /** One first attempt plus spring.rabbitmq.listener.simple.retry.max-retries (5). */
    private static final int MAX_ATTEMPTS = 6;
    /** spring.rabbitmq.listener.simple.retry.initial-interval in the integration profile. */
    private static final long INITIAL_INTERVAL_MILLIS = 200;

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

        // These tests cover the consumer, not the CSV work, so the data steps run without input files.
        doNothing().when(validateStepHandler).execute(any());
        doNothing().when(transformStepHandler).execute(any());
    }

    @Test
    void should_complete_a_published_job_and_release_its_lock() {
        JobMessage message = givenJobExecution(JobExecutionStatus.PENDING);

        publish(message);

        awaitStatus(message, JobExecutionStatus.COMPLETED);
        assertThat(findJobExecution(message).getAttemptCount()).isZero();
        assertThat(redisTemplate.hasKey(lockKey(message))).isFalse();
    }

    @Test
    void should_run_a_job_left_by_a_crashed_worker_once_its_lock_expires() {
        // A crashed worker leaves the row RUNNING and its lock in Redis until the TTL runs out.
        JobMessage message = givenJobExecution(JobExecutionStatus.RUNNING);
        redisTemplate.opsForValue().set(lockKey(message), "crashed-worker", STALE_LOCK_TTL);

        publish(message);

        await().during(Duration.ofSeconds(2)).atMost(Duration.ofSeconds(3))
            .until(() -> findJobExecution(message).getStatus() == JobExecutionStatus.RUNNING);
        verify(jobExecutionService, never()).process(any());

        awaitStatus(message, JobExecutionStatus.COMPLETED);
        assertThat(findJobExecution(message).getAttemptCount()).isZero();
        assertThat(redisTemplate.hasKey(lockKey(message))).isFalse();
    }

    @Test
    void should_run_a_job_only_once_when_its_message_is_published_twice() {
        JobMessage message = givenJobExecution(JobExecutionStatus.PENDING);

        publish(message);
        publish(message);

        verify(jobExecutionService, timeout(15_000).times(2)).process(message);
        assertThat(findJobExecution(message).getStatus()).isEqualTo(JobExecutionStatus.COMPLETED);
        verify(jobExecutionRepository, times(1)).updateJobExecution(
            message.jobExecutionId(), new UpdateJobExecution(JobExecutionStatus.RUNNING, null, null)
        );
    }

    @Test
    void should_dead_letter_a_job_whose_lock_is_never_released() {
        JobMessage message = givenJobExecution(JobExecutionStatus.RUNNING);
        redisTemplate.opsForValue().set(lockKey(message), "stuck-worker");

        publish(message);

        JobMessage deadLettered = await().atMost(Duration.ofSeconds(15)).until(
            () -> rabbitTemplate.receiveAndConvert(JobQueues.DEAD_LETTER_QUEUE, new ParameterizedTypeReference<JobMessage>() {}),
            received -> received != null
        );
        assertThat(deadLettered).isEqualTo(message);
        verify(jobExecutionService, never()).process(any());
        assertThat(findJobExecution(message).getStatus()).isEqualTo(JobExecutionStatus.RUNNING);
        assertThat(findJobExecution(message).getAttemptCount()).isZero();
    }

    @Test
    void should_record_each_failed_attempt_with_growing_waits_until_retries_run_out() {
        JobMessage message = ExecutionFixtures.messageFor(fixtures.givenRun(StepType.TRANSFORM).get(0));
        doThrow(new IllegalStateException("boom")).when(transformStepHandler).execute(any());
        List<Long> attemptTimes = recordAttemptTimes(message);

        publish(message);

        awaitStatus(message, JobExecutionStatus.FAILED);
        JobExecution failed = findJobExecution(message);
        assertThat(failed.getAttemptCount()).isEqualTo(MAX_ATTEMPTS);
        assertThat(failed.getLastError()).isEqualTo("boom");
        assertThat(attemptTimes).hasSize(MAX_ATTEMPTS);
        List<Long> waits = waitsBetween(attemptTimes);
        assertThat(waits.get(0)).isGreaterThanOrEqualTo(INITIAL_INTERVAL_MILLIS);
        assertThat(waits.get(waits.size() - 1)).isGreaterThan(waits.get(0));
    }

    @Test
    void should_fail_a_job_straight_away_without_retries_when_its_step_fails_permanently() {
        List<JobExecution> jobs = fixtures.givenRun(StepType.TRANSFORM, StepType.NOTIFY);
        JobExecution job = jobs.get(0);
        JobMessage message = ExecutionFixtures.messageFor(job);
        doThrow(new StepFailedException("Operation 1 (filterRows): column 'status' does not exist", "TRANSFORM_FAILED"))
            .when(transformStepHandler).execute(any());

        publish(message);

        JobMessage deadLettered = await().atMost(Duration.ofSeconds(15)).until(
            () -> rabbitTemplate.receiveAndConvert(JobQueues.DEAD_LETTER_QUEUE, new ParameterizedTypeReference<JobMessage>() {}),
            received -> received != null
        );
        assertThat(deadLettered).isEqualTo(message);

        JobExecution failed = findJobExecution(message);
        assertThat(failed.getStatus()).isEqualTo(JobExecutionStatus.FAILED);
        assertThat(failed.getAttemptCount()).isZero();
        assertThat(failed.getLastError()).isEqualTo("Operation 1 (filterRows): column 'status' does not exist");
        assertThat(fixtures.runStatus(job.getExecutionId())).isEqualTo(WorkflowExecutionStatus.FAILED);
        assertThat(fixtures.reload(jobs.get(1)).getStatus()).isEqualTo(JobExecutionStatus.PENDING);
        verify(jobExecutionService, times(1)).process(message);
    }

    /**
     * Records when each failed attempt is counted, letting the real increment still run.
     *
     * @return The attempt times in milliseconds, filled in as the listener retries.
     */
    private List<Long> recordAttemptTimes(JobMessage message) {
        List<Long> times = new CopyOnWriteArrayList<>();
        doAnswer(invocation -> {
            times.add(System.currentTimeMillis());
            return invocation.callRealMethod();
        }).when(jobExecutionService).incrementAttemptCount(eq(message.jobExecutionId()), any());
        return times;
    }

    private List<Long> waitsBetween(List<Long> times) {
        return java.util.stream.IntStream.range(1, times.size())
            .mapToObj(i -> times.get(i) - times.get(i - 1))
            .toList();
    }

    private JobMessage givenJobExecution(JobExecutionStatus status) {
        return ExecutionFixtures.messageFor(fixtures.givenJob(status));
    }

    private void publish(JobMessage message) {
        rabbitTemplate.convertAndSend(JobQueues.JOB_EXCHANGE, JobQueues.JOB_ROUTING_KEY, message);
    }

    private void awaitStatus(JobMessage message, JobExecutionStatus status) {
        await().atMost(Duration.ofSeconds(15))
            .until(() -> findJobExecution(message).getStatus() == status);
    }

    private JobExecution findJobExecution(JobMessage message) {
        return jobExecutionRepository.findById(message.jobExecutionId()).orElseThrow();
    }

    private String lockKey(JobMessage message) {
        return "job-lock:" + message.jobExecutionId();
    }
}
