package com.ema.apigateway.support;

import org.mockito.Mockito;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/**
 * Supplies a mock {@link RabbitTemplate} for the test profile, which excludes RabbitMQ auto-configuration,
 * so beans that publish jobs can still be created without a broker.
 */
@Configuration
@Profile("test")
public class TestMessagingConfig {
    @Bean
    public RabbitTemplate rabbitTemplate() {
        return Mockito.mock(RabbitTemplate.class);
    }
}
