package com.ema.apigateway.execution.messaging;

import com.ema.apigateway.execution.services.ExecutionStreamService;
import com.ema.shared.messaging.ExecutionEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * Receives execution events published to Redis by the worker and by any gateway instance.
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class ExecutionEventListener implements MessageListener {
    private final ObjectMapper objectMapper;
    private final ExecutionStreamService executionStreamService;

    @Override
    public void onMessage(@NonNull Message message, byte[] pattern) {
        try {
            ExecutionEvent event = objectMapper.readValue(message.getBody(), ExecutionEvent.class);

            executionStreamService.dispatch(event);
        } catch (Exception e) {
            // Thrown exceptions would reach the listener container, so a bad message is logged and skipped.
            log.error("Failed to handle execution event: {}", e.getMessage(), e);
        }
    }
}
