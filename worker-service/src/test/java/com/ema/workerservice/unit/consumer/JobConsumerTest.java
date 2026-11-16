package com.ema.workerservice.unit.consumer;

import com.ema.shared.messaging.JobMessage;
import com.ema.workerservice.config.settings.WorkerSettings;
import com.ema.workerservice.consumer.JobConsumer;
import com.ema.workerservice.exceptions.LockNotAcquiredException;
import com.ema.workerservice.exceptions.NotFoundException;
import com.ema.workerservice.exceptions.StepFailedException;
import com.ema.workerservice.execution.services.JobExecutionService;
import com.ema.workerservice.lock.DistributedLockService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JobConsumerTest {
    private static final String TOKEN = "lock-token";

    private final JobMessage message = new JobMessage(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
    private final String lockKey = "job-lock:" + message.jobExecutionId();

    @Mock
    private JobExecutionService jobExecutionService;

    @Mock
    private DistributedLockService lockService;

    private JobConsumer jobConsumer;

    @BeforeEach
    void setUp() {
        WorkerSettings settings = new WorkerSettings(Duration.ofSeconds(30), Duration.ZERO);
        jobConsumer = new JobConsumer(jobExecutionService, lockService, settings);
    }

    @Test
    void should_process_the_job_and_release_the_lock_when_the_lock_is_acquired() {
        givenLockIsAcquired();

        jobConsumer.handle(message);

        verify(jobExecutionService).process(message);
        verify(lockService).release(lockKey, TOKEN);
    }

    @Test
    void should_throw_without_processing_when_the_lock_is_held_by_another_worker() {
        when(lockService.tryAcquire(eq(lockKey), any(Duration.class))).thenReturn(Optional.empty());

        assertThatThrownBy(() -> jobConsumer.handle(message)).isInstanceOf(LockNotAcquiredException.class);

        verify(jobExecutionService, never()).process(any());
        verify(jobExecutionService, never()).incrementAttemptCount(any(), any());
        verify(lockService, never()).release(anyString(), anyString());
    }

    @Test
    void should_record_the_attempt_rethrow_and_release_the_lock_when_processing_fails() {
        givenLockIsAcquired();
        doThrow(new IllegalStateException("boom")).when(jobExecutionService).process(message);

        assertThatThrownBy(() -> jobConsumer.handle(message)).isInstanceOf(IllegalStateException.class);

        verify(jobExecutionService).incrementAttemptCount(eq(message.jobExecutionId()), any());
        verify(lockService).release(lockKey, TOKEN);
    }

    @Test
    void should_reject_without_retry_and_release_the_lock_when_the_job_does_not_exist() {
        givenLockIsAcquired();
        doThrow(new NotFoundException("missing", "JOB_EXECUTION_NOT_FOUND")).when(jobExecutionService).process(message);

        assertThatThrownBy(() -> jobConsumer.handle(message)).isInstanceOf(AmqpRejectAndDontRequeueException.class);

        verify(jobExecutionService, never()).incrementAttemptCount(any(), any());
        verify(lockService).release(lockKey, TOKEN);
    }

    @Test
    void should_mark_the_job_failed_with_its_error_and_reject_without_retry_when_the_step_fails_permanently() {
        givenLockIsAcquired();
        doThrow(new StepFailedException("Row 3: expected 4 fields, found 3", "CSV_VALIDATION_FAILED"))
            .when(jobExecutionService).process(message);

        assertThatThrownBy(() -> jobConsumer.handle(message)).isInstanceOf(AmqpRejectAndDontRequeueException.class);

        verify(jobExecutionService).markFailed(message.jobExecutionId(), "Row 3: expected 4 fields, found 3");
        verify(jobExecutionService, never()).incrementAttemptCount(any(), any());
        verify(lockService).release(lockKey, TOKEN);
    }

    private void givenLockIsAcquired() {
        when(lockService.tryAcquire(eq(lockKey), any(Duration.class))).thenReturn(Optional.of(TOKEN));
    }
}
