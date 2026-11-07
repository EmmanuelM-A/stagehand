package com.ema.workerservice.steps.handlers;

import com.ema.shared.execution.StepType;
import com.ema.workerservice.config.settings.WorkerSettings;
import org.springframework.stereotype.Component;

@Component
public class TransformStepHandler extends SimulatedStepHandler {
    public TransformStepHandler(WorkerSettings workerSettings) {
        super(workerSettings);
    }

    @Override
    public StepType type() {
        return StepType.TRANSFORM;
    }
}
