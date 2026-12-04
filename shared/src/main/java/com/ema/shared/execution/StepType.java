package com.ema.shared.execution;

import com.ema.shared.steps.NotifyConfig;
import com.ema.shared.steps.ReportConfig;
import com.ema.shared.steps.StepConfig;
import com.ema.shared.steps.TransformConfig;
import com.ema.shared.steps.ValidateConfig;

public enum StepType {
    VALIDATE(ValidateConfig.class),
    TRANSFORM(TransformConfig.class),
    GENERATE_REPORT(ReportConfig.class),
    NOTIFY(NotifyConfig.class);

    private final Class<? extends StepConfig> configType;

    StepType(Class<? extends StepConfig> configType) {
        this.configType = configType;
    }

    public Class<? extends StepConfig> configType() {
        return configType;
    }
}
