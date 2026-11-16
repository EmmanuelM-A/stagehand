package com.ema.shared.steps;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

import java.util.List;

public record ReportConfig(
    @Pattern(regexp = ".*\\S.*", message = "The group by column must not be blank")
    String groupBy,
    List<@NotBlank(message = "Sum column names must not be blank") String> sumColumns
) implements StepConfig {
    public ReportConfig {
        sumColumns = sumColumns == null ? List.of() : sumColumns;
    }
}
