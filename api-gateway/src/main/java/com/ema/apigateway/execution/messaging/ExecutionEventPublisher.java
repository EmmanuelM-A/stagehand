package com.ema.apigateway.execution.messaging;

import com.ema.shared.messaging.ExecutionChannels;
import com.ema.shared.messaging.ExecutionEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import tools.jackson.databind.ObjectMapper;

@Component
@Slf4j
@RequiredArgsConstructor
public class ExecutionEventPublisher {
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    // Runs only after the transaction commits, so a stream never shows a status that isn't saved yet.
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void publish(ExecutionEvent event) {
        try {
            redisTemplate.convertAndSend(
                ExecutionChannels.channel(event.executionId()), objectMapper.writeValueAsString(event)
            );
        } catch (Exception e) {
            // The change is already committed, so throwing here would only turn a successful request into an error.
            log.error("Failed to publish execution event for '{}': {}", event.executionId(), e.getMessage(), e);
        }
    }
}
