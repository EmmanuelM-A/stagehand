package com.ema.workerservice.config;

import com.ema.shared.messaging.JobQueues;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.*;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.amqp.autoconfigure.RabbitListenerRetrySettingsCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitConfig {
    /**
     * Creates the main job exchange.
     */
    @Bean
    public DirectExchange jobExchange() {
        return ExchangeBuilder.directExchange(JobQueues.JOB_EXCHANGE)
            .durable(true)
            .build();
    }

    /**
     * Creates the main job queue with dead-letter exchange and routing key configured.
     */
    @Bean
    public Queue jobQueue() {
        return QueueBuilder.durable(JobQueues.JOB_QUEUE)
            .deadLetterExchange(JobQueues.DEAD_LETTER_EXCHANGE)
            .deadLetterRoutingKey(JobQueues.DEAD_LETTER_ROUTING_KEY)
            .build();
    }

    /**
     * Creates the binding between the job queue and the job exchange.
     */
    @Bean
    public Binding jobBinding(Queue jobQueue, DirectExchange jobExchange) {
        return BindingBuilder.bind(jobQueue)
            .to(jobExchange)
            .with(JobQueues.JOB_ROUTING_KEY);
    }

    /**
     * Creates the dead letter exchange.
     */
    @Bean
    public DirectExchange deadLetterExchange() {
        return ExchangeBuilder.directExchange(JobQueues.DEAD_LETTER_EXCHANGE)
            .durable(true)
            .build();
    }

    /**
     * Creates the dead letter queue.
     */
    @Bean
    public Queue deadLetterQueue() {
        return QueueBuilder.durable(JobQueues.DEAD_LETTER_QUEUE)
            .build();
    }

    /**
     * Creates the binding between the dead letter queue and the dead letter exchange.
     */
    @Bean
    public Binding deadLetterBinding(Queue deadLetterQueue, DirectExchange deadLetterExchange) {
        return BindingBuilder.bind(deadLetterQueue)
            .to(deadLetterExchange)
            .with(JobQueues.DEAD_LETTER_ROUTING_KEY);
    }

    @Bean
    public MessageConverter jsonMessageConverter() {
        return new JacksonJsonMessageConverter();
    }

    /**
     * Skips listener retries for a rejected message, so it goes straight to the recoverer and the DLQ.
     * The listener retry otherwise retries every exception, this one included.
     */
    @Bean
    public RabbitListenerRetrySettingsCustomizer rejectedMessagesAreNotRetried() {
        return settings -> settings.setExceptionPredicate(throwable -> !isRejected(throwable));
    }

    private static boolean isRejected(Throwable throwable) {
        for (Throwable current = throwable; current != null; current = current.getCause()) {
            if (current instanceof AmqpRejectAndDontRequeueException) {
                return true;
            }
        }
        return false;
    }
}
