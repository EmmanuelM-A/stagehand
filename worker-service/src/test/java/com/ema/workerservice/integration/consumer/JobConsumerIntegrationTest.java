package com.ema.workerservice.integration.consumer;

import com.ema.shared.execution.JobExecutionStatus;
import com.ema.shared.messaging.JobMessage;
import com.ema.shared.messaging.JobQueues;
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

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class JobConsumerIntegrationTest extends AbstractIntegrationTest {
    private static final Duration STALE_LOCK_TTL = Duration.ofSeconds(3);

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @Autowired
    private AmqpAdmin amqpAdmin;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private ExecutionFixtures fixtures;

    @BeforeEach
    void setUp() {
        amqpAdmin.purgeQueue(JobQueues.JOB_QUEUE, false);
        amqpAdmin.purgeQueue(JobQueues.DEAD_LETTER_QUEUE, false);
        redisTemplate.delete(redisTemplate.keys("job-lock:*"));
        fixtures = new ExecutionFixtures(jdbcTemplate, jobExecutionRepository);
        fixtures.deleteAll();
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
