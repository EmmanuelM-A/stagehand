package com.ema.apigateway.config;

import com.ema.shared.messaging.JobQueues;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.ExchangeBuilder;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitConfig {
    // Declared here as well as in the worker so publishing works even before a worker has started.
    @Bean
    public DirectExchange jobExchange() {
        return ExchangeBuilder.directExchange(JobQueues.JOB_EXCHANGE)
            .durable(true)
            .build();
    }

    @Bean
    public MessageConverter jsonMessageConverter() {
        return new JacksonJsonMessageConverter();
    }
}
