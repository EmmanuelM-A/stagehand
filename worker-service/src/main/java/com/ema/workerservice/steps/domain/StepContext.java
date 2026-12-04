package com.ema.workerservice.steps.domain;

import com.ema.shared.execution.StepType;
import com.ema.shared.steps.StepConfig;

import java.util.UUID;

public record StepContext(
    UUID jobExecutionId,
    UUID executionId,
    UUID workflowId,
    UUID stepId,
    StepType stepType,
    int stepOrder,
    StepConfig config,
    UUID inputFileId
) {
    // Each handler knows its own config type, e.g. context.configAs(NotifyConfig.class).
    public <T extends StepConfig> T configAs(Class<T> type) {
        return type.cast(config);
    }
}
