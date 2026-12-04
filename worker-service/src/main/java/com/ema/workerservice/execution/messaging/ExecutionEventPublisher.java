package com.ema.workerservice.execution.messaging;

import com.ema.shared.messaging.ExecutionChannels;
import com.ema.shared.messaging.ExecutionEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Slf4j
@Component
@RequiredArgsConstructor
public class ExecutionEventPublisher {
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    // A failure is only logged, since JobConsumer would otherwise retry a step that already ran.
    public void publish(ExecutionEvent event) {
        try {
            redisTemplate.convertAndSend(
                ExecutionChannels.channel(event.executionId()), objectMapper.writeValueAsString(event)
            );
        } catch (Exception e) {
            log.warn(
                "Failed to publish execution event for executionId: {}. Error: {}",
                event.executionId(), e.getMessage()
            );
        }
    }
}
