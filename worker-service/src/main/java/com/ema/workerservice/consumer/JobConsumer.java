package com.ema.workerservice.consumer;

import com.ema.shared.messaging.JobMessage;
import com.ema.shared.messaging.JobQueues;
import com.ema.workerservice.exceptions.NotFoundException;
import com.ema.workerservice.execution.services.JobExecutionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class JobConsumer {
    private final JobExecutionService jobExecutionService;

    @RabbitListener(queues = JobQueues.JOB_QUEUE)
    public void handle(JobMessage message) {
        log.info("Received job '{}'", message.jobExecutionId());

        try {
            jobExecutionService.process(message);
        } catch (NotFoundException e) {
            // Retrying can't make a missing row appear, so send it straight to the DLQ instead of requeueing.
            throw new AmqpRejectAndDontRequeueException(e.getMessage(), e);
        } catch (Exception e) {
            // Any other exception is likely a transient issue, so let the message be retried.
            int attempt = jobExecutionService.incrementAttemptCount(message.jobExecutionId(), e.getMessage());
            log.warn("Error processing job '{}', attempt {}: {}", message.jobExecutionId(), attempt, e.getMessage());
            throw e;
        }

        log.info("Completed job '{}'", message.jobExecutionId());
    }
}
