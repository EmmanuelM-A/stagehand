package com.ema.shared.steps;

import jakarta.validation.constraints.Size;

public record NotifyConfig(
    @Size(max = 1000, message = "The message must be 1000 characters or fewer")
    String message
) implements StepConfig {
}
