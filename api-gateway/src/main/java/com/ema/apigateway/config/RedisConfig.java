package com.ema.apigateway.config;

import com.ema.apigateway.execution.messaging.ExecutionEventListener;
import com.ema.shared.messaging.ExecutionChannels;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.PatternTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

@Configuration
public class RedisConfig {
    @Bean
    public RedisMessageListenerContainer executionEventListenerContainer(
        RedisConnectionFactory connectionFactory,
        ExecutionEventListener executionEventListener
    ) {
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(connectionFactory);
        container.addMessageListener(executionEventListener, new PatternTopic(ExecutionChannels.PATTERN));
        return container;
    }
}
