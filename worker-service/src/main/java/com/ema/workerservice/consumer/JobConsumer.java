package com.ema.workerservice.consumer;

import com.ema.shared.messaging.JobMessage;
import com.ema.shared.messaging.JobQueues;
import com.ema.workerservice.config.settings.WorkerSettings;
import com.ema.workerservice.exceptions.LockNotAcquiredException;
import com.ema.workerservice.exceptions.NotFoundException;
import com.ema.workerservice.exceptions.StepFailedException;
import com.ema.workerservice.execution.services.JobExecutionService;
import com.ema.workerservice.lock.DistributedLockService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Slf4j
@Component
@RequiredArgsConstructor
public class JobConsumer {
    private final JobExecutionService jobExecutionService;
    private final DistributedLockService lockService;
    private final WorkerSettings workerSettings;

    @RabbitListener(queues = JobQueues.JOB_QUEUE)
    public void handle(JobMessage message) {
        log.info("Received job '{}'", message.jobExecutionId());

        String lockKey = "job-lock:" + message.jobExecutionId();
        Optional<String> token = lockService.tryAcquire(lockKey, workerSettings.lockTtl());

        // A held lock on redelivery usually belongs to a crashed worker, so retry until its TTL expires
        // instead of acking the message and losing the job.
        if (token.isEmpty()) {
            log.info("Job '{}' is locked by another worker, retrying later", message.jobExecutionId());
            throw new LockNotAcquiredException(
                "The job execution is locked by another worker",
                "JOB_EXECUTION_LOCKED"
            );
        }

        try {
            jobExecutionService.process(message);
        } catch (NotFoundException e) {
            // Retrying can't make a missing row appear,
            // so send it straight to the DLQ instead of adding it back to the queue.
            throw new AmqpRejectAndDontRequeueException(e.getMessage(), e);
        } catch (StepFailedException e) {
            // Retrying would fail the same way, so the job fails now and the attempt count is left alone.
            jobExecutionService.markFailed(message.jobExecutionId(), e.getMessage());
            log.warn("Job '{}' failed permanently: {}", message.jobExecutionId(), e.getMessage());
            throw new AmqpRejectAndDontRequeueException(e.getMessage(), e);
        } catch (Exception e) {
            // Any other exception is likely a transient issue, so let the message be retried.
            int attempt = jobExecutionService.incrementAttemptCount(message.jobExecutionId(), e.getMessage());
            log.warn("Error processing job '{}', attempt {}: {}", message.jobExecutionId(), attempt, e.getMessage());
            throw e;
        } finally {
            lockService.release(lockKey, token.get());
        }

        log.info("Completed job '{}'", message.jobExecutionId());
    }
}
