package com.ema.apigateway.workflow.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public record CreateWorkflow(
    @NotBlank @Size(max = 255) String name,
    @NotEmpty List<@NotNull @Valid CreateWorkflowStep> steps
) {
    // Copied without List.copyOf, which rejects nulls, so @NotNull can still report a null step as a 400.
    public CreateWorkflow {
        steps = steps == null ? null : Collections.unmodifiableList(new ArrayList<>(steps));
    }
}
