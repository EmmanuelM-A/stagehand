package com.ema.apigateway.support;

import org.mockito.Mockito;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * Supplies a mock {@link RabbitTemplate} and {@link StringRedisTemplate} for the test profile, which excludes
 * RabbitMQ and Redis auto-configuration, so beans that publish jobs and execution events can still be created
 * without a broker.
 */
@Configuration
@Profile("test")
public class TestMessagingConfig {
    @Bean
    public RabbitTemplate rabbitTemplate() {
        return Mockito.mock(RabbitTemplate.class);
    }

    @Bean
    public StringRedisTemplate stringRedisTemplate() {
        return Mockito.mock(StringRedisTemplate.class);
    }
}
