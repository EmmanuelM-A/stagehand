package com.ema.apigateway.workflow.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public record ReplaceWorkflowSteps(
    @NotNull Integer version,
    @NotEmpty List<@NotNull @Valid ReplaceWorkflowStep> steps
) {
    // Copied without List.copyOf, which rejects nulls, so @NotNull can still report a null step as a 400.
    public ReplaceWorkflowSteps {
        steps = steps == null ? null : Collections.unmodifiableList(new ArrayList<>(steps));
    }
}
