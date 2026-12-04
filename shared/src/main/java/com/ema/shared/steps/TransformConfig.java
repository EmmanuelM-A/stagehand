package com.ema.shared.steps;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record TransformConfig(
    @NotEmpty(message = "Transform steps must have at least one operation")
    List<@NotNull(message = "Operations must not be null") @Valid TransformOperation> operations
) implements StepConfig {
}
