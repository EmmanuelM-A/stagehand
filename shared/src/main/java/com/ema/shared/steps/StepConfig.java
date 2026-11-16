package com.ema.shared.steps;

/**
 * The parsed form of a workflow step's {@code config} JSON. Each step type has its own record.
 */
public sealed interface StepConfig permits ValidateConfig, TransformConfig, ReportConfig, NotifyConfig {
}
