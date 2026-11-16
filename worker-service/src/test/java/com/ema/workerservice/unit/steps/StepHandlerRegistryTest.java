package com.ema.workerservice.unit.steps;

import com.ema.shared.execution.StepType;
import com.ema.workerservice.config.settings.WorkerSettings;
import com.ema.workerservice.steps.handlers.GenerateReportStepHandler;
import com.ema.workerservice.steps.handlers.NotifyStepHandler;
import com.ema.workerservice.steps.handlers.StepHandler;
import com.ema.workerservice.steps.handlers.StepHandlerRegistry;
import com.ema.workerservice.steps.handlers.TransformStepHandler;
import com.ema.workerservice.steps.handlers.ValidateStepHandler;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StepHandlerRegistryTest {
    private final WorkerSettings settings = new WorkerSettings(Duration.ofSeconds(30), Duration.ZERO);

    @Test
    void should_return_the_handler_registered_for_each_step_type() {
        List<StepHandler> handlers = List.of(
            new ValidateStepHandler(settings),
            new TransformStepHandler(settings),
            new GenerateReportStepHandler(settings),
            new NotifyStepHandler(notification -> { })
        );

        StepHandlerRegistry registry = new StepHandlerRegistry(handlers);

        for (StepType stepType : StepType.values()) {
            assertThat(registry.getHandler(stepType)).map(StepHandler::type).contains(stepType);
        }
    }

    @Test
    void should_return_empty_for_a_step_type_without_a_handler() {
        StepHandlerRegistry registry = new StepHandlerRegistry(List.of(new ValidateStepHandler(settings)));

        assertThat(registry.getHandler(StepType.NOTIFY)).isEmpty();
    }

    @Test
    void should_refuse_two_handlers_for_the_same_step_type() {
        List<StepHandler> handlers = List.of(new ValidateStepHandler(settings), new ValidateStepHandler(settings));

        assertThatThrownBy(() -> new StepHandlerRegistry(handlers)).isInstanceOf(IllegalStateException.class);
    }
}
