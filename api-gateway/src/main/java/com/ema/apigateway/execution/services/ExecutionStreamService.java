package com.ema.apigateway.execution.services;

import com.ema.apigateway.config.settings.ExecutionSettings;
import com.ema.apigateway.execution.dto.ExecutionSnapshot;
import com.ema.shared.execution.WorkflowExecutionStatus;
import com.ema.shared.messaging.ExecutionEvent;
import jakarta.validation.constraints.NotNull;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
@Slf4j
@Validated
public class ExecutionStreamService {
    private final ConcurrentHashMap<UUID, Set<SseEmitter>> emitters;
    private final ExecutionService executionService;
    private final ExecutionSettings executionSettings;
    private static final Set<WorkflowExecutionStatus> TERMINAL_RUN_STATUSES = Set.of(
        WorkflowExecutionStatus.COMPLETED,
        WorkflowExecutionStatus.FAILED,
        WorkflowExecutionStatus.CANCELLED
    );

    public ExecutionStreamService(
        ExecutionService executionService,
        ExecutionSettings executionSettings
    ) {
        this.emitters = new ConcurrentHashMap<>();
        this.executionService = executionService;
        this.executionSettings = executionSettings;
    }

    public void subscribe(@NotNull UUID executionId, @NotNull UUID userId) {
        // Checks if the execution exists and belongs to the user
        executionService.getExecution(executionId, userId);

        SseEmitter emitter = new SseEmitter(executionSettings.streamTimeoutMins() * 60 * 1000L);

        emitters.compute(executionId, (id, set) -> {
            Set<SseEmitter> current = set == null ? ConcurrentHashMap.newKeySet() : set;
            current.add(emitter);
            return current;
        });

        emitter.onCompletion(() -> remove(executionId, emitter));
        emitter.onTimeout(() -> {
            remove(executionId, emitter);
            emitter.complete();
        });
        emitter.onError(e -> remove(executionId, emitter));

        // SEND A SNAPSHOT OF THE CURRENT EXECUTION STATE
        ExecutionSnapshot snapshot = executionService.getExecutionSnapshot(executionId, userId);

        try {
            emitter.send(SseEmitter.event().name("snapshot").data(snapshot));
        } catch (IOException e) {
            log.warn(
                "Failed to send execution snapshot for execution '{}': {}",
                executionId, e.getMessage()
            );
            remove(executionId, emitter);
        }

    }

    public void dispatch(ExecutionEvent event) {
        Set<SseEmitter> targets = emitters.get(event.executionId());

        // If there are no subscribers for the execution, it means this instance of the API Gateway is not
        // responsible for the execution, so we can ignore the event.
        if (targets == null) {
            log.debug("No subscribers for the execution '{}'", event.executionId());
            return;
        }

        log.debug("Dispatching event for execution '{}' to {} subscribers", event.executionId(), targets.size());

        // These are the names the frontend expects to receive in the event stream.
        // The frontend uses these names to determine how to handle the event.
        String name = event.runStatus() != null ? "run" : "job";

        for(SseEmitter emitter : targets) {
            try {
                emitter.send(SseEmitter.event().name(name).data(event));
            } catch (IOException | IllegalStateException e) {
                // IOExceptions: The connection is closed or broken, like the browser tab was closed or the
                // network connection was lost.
                // IllegalStateException: The emitter has already been completed, which can happen if the
                // client disconnects and the onCompletion callback is called before the send method is called.
                log.warn(
                    "Failed to send event to subscriber for execution '{}': {}",
                    event.executionId(), e.getMessage()
                );
                remove(event.executionId(), emitter);
            }
        }

        if(event.runStatus() != null && TERMINAL_RUN_STATUSES.contains(event.runStatus())) {
            log.debug(
                "Execution '{}' has reached a terminal status '{}', removing all subscribers",
                event.executionId(), event.runStatus()
            );
            targets.forEach(SseEmitter::complete);
        }
    }

    private void remove(UUID executionId, SseEmitter emitter) {
        emitters.computeIfPresent(executionId, (id, set) -> {
            set.remove(emitter);
            return set.isEmpty() ? null : set;
        });
    }
}
