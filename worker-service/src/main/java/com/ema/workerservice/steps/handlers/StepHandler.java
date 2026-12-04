package com.ema.workerservice.steps.handlers;

import com.ema.shared.execution.StepType;
import com.ema.workerservice.steps.domain.StepContext;

public interface StepHandler {
    StepType type();

    void execute(StepContext context);
}
