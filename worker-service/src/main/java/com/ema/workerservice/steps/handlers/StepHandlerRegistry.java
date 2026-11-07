package com.ema.workerservice.steps.handlers;

import com.ema.shared.execution.StepType;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
public class StepHandlerRegistry {
    private final Map<StepType, StepHandler> handlers;

    public StepHandlerRegistry(List<StepHandler> stepHandlers) {
        handlers = stepHandlers.stream()
            .collect(Collectors.toMap(StepHandler::type, Function.identity()));
    }

    public Optional<StepHandler> getHandler(StepType stepType) {
        return Optional.ofNullable(handlers.get(stepType));
    }
}
