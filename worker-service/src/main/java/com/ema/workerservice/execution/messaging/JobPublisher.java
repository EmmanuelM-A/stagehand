package com.ema.workerservice.execution.messaging;

import com.ema.shared.messaging.JobMessage;
import com.ema.shared.messaging.JobQueues;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class JobPublisher {
    private final RabbitTemplate rabbitTemplate;

    public void publish(JobMessage message) {
        try {
            rabbitTemplate.convertAndSend(JobQueues.JOB_EXCHANGE, JobQueues.JOB_ROUTING_KEY, message);
        } catch (AmqpException e) {
            // The previous job is already committed as COMPLETED, so a retry would skip it rather than republish.
            log.error("Failed to publish job '{}': {}", message.jobExecutionId(), e.getMessage(), e);
        }
    }
}
