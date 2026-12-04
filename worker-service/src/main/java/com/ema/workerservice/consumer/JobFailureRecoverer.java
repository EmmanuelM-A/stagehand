package com.ema.workerservice.consumer;

import com.ema.shared.messaging.JobMessage;
import com.ema.workerservice.exceptions.LockNotAcquiredException;
import com.ema.workerservice.execution.services.JobExecutionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.retry.MessageRecoverer;
import org.springframework.amqp.rabbit.retry.RejectAndDontRequeueRecoverer;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * Marks a job as failed when it has exhausted its retries, unless the failure was caused by a held lock.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JobFailureRecoverer implements MessageRecoverer {
    private final JobExecutionService jobExecutionService;
    private final ObjectMapper objectMapper;
    private final MessageRecoverer deadLetterRecoverer = new RejectAndDontRequeueRecoverer();

    @Override
    public void recover(@NonNull Message message, @NonNull Throwable cause) {
        // A job whose lock never freed up is still owned by another worker, so its rows are left alone.
        if (!isCausedBy(cause)) {
            markFailed(message);
        }

        deadLetterRecoverer.recover(message, cause);
    }

    private void markFailed(Message message) {
        try {
            JobMessage jobMessage = objectMapper.readValue(message.getBody(), JobMessage.class);
            jobExecutionService.markFailed(jobMessage.jobExecutionId());
            log.warn("Job '{}' ran out of retries and was marked as failed", jobMessage.jobExecutionId());
        } catch (Exception e) {
            // The message still has to reach the DLQ, so a failure here is only logged.
            log.error("Failed to mark an exhausted job as failed: {}", e.getMessage(), e);
        }
    }

    private static boolean isCausedBy(@NonNull Throwable throwable) {
        for (Throwable current = throwable; current != null; current = current.getCause()) {
            if (current instanceof LockNotAcquiredException) {
                return true;
            }
        }
        return false;
    }
}
