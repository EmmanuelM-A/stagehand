package com.ema.workerservice.steps.handlers;

import com.ema.workerservice.config.settings.WorkerSettings;
import com.ema.workerservice.steps.domain.StepContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// Stands in for real step work until each step type gets its own logic.
@Slf4j
@RequiredArgsConstructor
public abstract class SimulatedStepHandler implements StepHandler {
    private final WorkerSettings workerSettings;

    @Override
    public void execute(StepContext context) {
        log.info("Running {} step for job '{}'", type(), context.jobExecutionId());

        try {
            Thread.sleep(workerSettings.simulatedWorkDuration().toMillis());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Job execution was interrupted", e);
        }
    }
}
