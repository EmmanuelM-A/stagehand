package com.ema.workerservice.unit.steps;

import com.ema.shared.execution.StepType;
import com.ema.workerservice.steps.handlers.GenerateReportStepHandler;
import com.ema.workerservice.steps.handlers.NotifyStepHandler;
import com.ema.workerservice.steps.handlers.StepHandler;
import com.ema.workerservice.steps.handlers.StepHandlerRegistry;
import com.ema.workerservice.steps.handlers.TransformStepHandler;
import com.ema.workerservice.steps.handlers.ValidateStepHandler;
import com.ema.workerservice.steps.notify.Notifier;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

class StepHandlerRegistryTest {
    @Test
    void should_return_the_handler_registered_for_each_step_type() {
        List<StepHandler> handlers = List.of(
            new ValidateStepHandler(null, null, null),
            new TransformStepHandler(null, null, null),
            new GenerateReportStepHandler(null, null, null, null, null, null),
            new NotifyStepHandler(mock(Notifier.class), null, null)
        );

        StepHandlerRegistry registry = new StepHandlerRegistry(handlers);

        for (StepType stepType : StepType.values()) {
            assertThat(registry.getHandler(stepType)).map(StepHandler::type).contains(stepType);
        }
    }

    @Test
    void should_return_empty_for_a_step_type_without_a_handler() {
        StepHandlerRegistry registry = new StepHandlerRegistry(List.of(new ValidateStepHandler(null, null, null)));

        assertThat(registry.getHandler(StepType.NOTIFY)).isEmpty();
    }

    @Test
    void should_refuse_two_handlers_for_the_same_step_type() {
        List<StepHandler> handlers = List.of(new ValidateStepHandler(null, null, null), new ValidateStepHandler(null, null, null));

        assertThatThrownBy(() -> new StepHandlerRegistry(handlers)).isInstanceOf(IllegalStateException.class);
    }
}
