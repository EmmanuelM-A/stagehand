package com.ema.workerservice.config;

import com.ema.shared.messaging.JobQueues;
import org.springframework.amqp.core.*;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.converter.JacksonJsonMessageConverter;
import org.springframework.messaging.converter.MessageConverter;

@Configuration
public class RabbitConfig {

    private RabbitConfig() {}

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

    @Bean
    public MessageConverter jsonMessageConverter() {
        return new JacksonJsonMessageConverter();
    }
}
