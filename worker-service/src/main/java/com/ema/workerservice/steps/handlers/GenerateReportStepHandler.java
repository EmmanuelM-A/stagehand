package com.ema.workerservice.steps.handlers;

import com.ema.shared.execution.StepType;
import com.ema.workerservice.config.settings.WorkerSettings;
import org.springframework.stereotype.Component;

@Component
public class GenerateReportStepHandler extends SimulatedStepHandler {
    public GenerateReportStepHandler(WorkerSettings workerSettings) {
        super(workerSettings);
    }

    @Override
    public StepType type() {
        return StepType.GENERATE_REPORT;
    }
}
