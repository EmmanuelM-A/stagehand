package com.ema.workerservice.execution.messaging;

import com.ema.shared.messaging.ExecutionChannels;
import com.ema.shared.messaging.ExecutionEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class ExecutionEventPublisher {
    private final RedisTemplate<String, ExecutionEvent> redisTemplate;

    public void publish(ExecutionEvent event) {
        try {
            redisTemplate.convertAndSend(ExecutionChannels.channel(event.executionId()), event);
        } catch (Exception e) {
            log.warn(
                "Failed to publish execution event for executionId: {}. Error: {}",
                event.executionId(), e.getMessage()
            );
        }
    }
}
