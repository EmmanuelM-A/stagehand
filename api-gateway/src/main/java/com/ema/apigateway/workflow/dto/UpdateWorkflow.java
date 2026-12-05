package com.ema.apigateway.workflow.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Optional;

public record UpdateWorkflow(
    Optional<@Pattern(regexp = ".*\\S.*", message = "must not be blank") @Size(max = 255) String> newName,
    @NotNull Integer version
) {}
