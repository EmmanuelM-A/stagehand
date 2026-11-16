package com.ema.shared.steps;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

import java.util.List;

public record ValidateConfig(
    List<@NotBlank(message = "Required column names must not be blank") String> requiredColumns,
    List<@NotBlank(message = "Numeric column names must not be blank") String> numericColumns,
    @Positive(message = "Max rows must be greater than 0")
    Integer maxRows
) implements StepConfig {
    public ValidateConfig {
        requiredColumns = requiredColumns == null ? List.of() : requiredColumns;
        numericColumns = numericColumns == null ? List.of() : numericColumns;
    }
}
