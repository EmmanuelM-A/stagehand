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
import java.time.Duration;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
@Slf4j
@Validated
public class ExecutionStreamService {
    private static final Set<WorkflowExecutionStatus> TERMINAL_RUN_STATUSES = Set.of(
        WorkflowExecutionStatus.COMPLETED,
        WorkflowExecutionStatus.FAILED,
        WorkflowExecutionStatus.CANCELLED
    );

    private final ConcurrentHashMap<UUID, Set<SseEmitter>> emitters;
    private final ExecutionService executionService;
    private final ExecutionSettings executionSettings;

    public ExecutionStreamService(
        ExecutionService executionService,
        ExecutionSettings executionSettings
    ) {
        this.emitters = new ConcurrentHashMap<>();
        this.executionService = executionService;
        this.executionSettings = executionSettings;
    }

    public SseEmitter subscribe(@NotNull UUID executionId, @NotNull UUID userId) {
        // Checked before registering, so another user's request never gets an emitter.
        executionService.getExecution(executionId, userId);

        SseEmitter emitter = new SseEmitter(Duration.ofMinutes(executionSettings.streamTimeoutMins()).toMillis());

        // Registered before the snapshot is read, so no event published in between is missed.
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

        ExecutionSnapshot snapshot = null;

        try {
            snapshot = executionService.getExecutionSnapshot(executionId, userId);
        } finally {
            // On a failure the emitter is never returned, so its callbacks would never fire to remove it.
            if (snapshot == null) {
                remove(executionId, emitter);
            }
        }

        if (snapshot == null) {
            emitter.completeWithError(new IllegalStateException("Failed to retrieve execution snapshot"));
            return emitter;
        }

        try {
            emitter.send(SseEmitter.event().name("snapshot").data(snapshot));
        } catch (IOException | IllegalStateException e) {
            log.debug("Failed to send execution snapshot for execution '{}': {}", executionId, e.getMessage());
            remove(executionId, emitter);
            return emitter;
        }

        if (TERMINAL_RUN_STATUSES.contains(snapshot.execution().status())) {
            emitter.complete();
        }

        return emitter;
    }

    public void dispatch(ExecutionEvent event) {
        Set<SseEmitter> targets = emitters.get(event.executionId());

        // Every gateway instance receives every event, and only the one holding the stream sends it.
        if (targets == null) {
            return;
        }

        String name = event.runStatus() != null ? "run" : "job";

        for (SseEmitter emitter : targets) {
            try {
                emitter.send(SseEmitter.event().name(name).data(event));
            } catch (IOException | IllegalStateException e) {
                // IOException: the client has disconnected. IllegalStateException: the emitter is already completed.
                log.debug("Failed to send event to subscriber for execution '{}': {}", event.executionId(), e.getMessage());
                remove(event.executionId(), emitter);
            }
        }

        if (event.runStatus() != null && TERMINAL_RUN_STATUSES.contains(event.runStatus())) {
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
