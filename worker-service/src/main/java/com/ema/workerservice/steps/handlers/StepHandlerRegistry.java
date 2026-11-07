package com.ema.workerservice.steps.handlers;

import com.ema.shared.execution.StepType;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

public class StepHandlerRegistry {
    private final Map<StepType, StepHandler> handlers;

    public StepHandlerRegistry(List<StepHandler> stepHandlers) {
        handlers = stepHandlers.stream()
            .collect(Collectors.toMap(StepHandler::type, Function.identity()));
    }

    public StepHandler getHandler(StepType stepType) {
        StepHandler handler = handlers.get(stepType);

        if (handler == null) {
            throw new IllegalArgumentException("No handler found for step type: " + stepType);
        }

        return handler;
    }
}
