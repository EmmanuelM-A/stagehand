package com.ema.apigateway.execution.messaging;

import com.ema.shared.messaging.JobQueues;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@Slf4j
public class JobPublisher {
    private final RabbitTemplate rabbitTemplate;

    public JobPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    // Runs only after the transaction commits, so the worker never receives a job whose rows aren't saved yet.
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void publish(JobReadyEvent event) {
        try {
            rabbitTemplate.convertAndSend(JobQueues.JOB_EXCHANGE, JobQueues.JOB_ROUTING_KEY, event.message());
        } catch (AmqpException e) {
            // The rows are already committed, so throwing here would only turn a started execution into an error response.
            log.error("Failed to publish job '{}': {}", event.message().jobExecutionId(), e.getMessage(), e);
        }
    }
}
