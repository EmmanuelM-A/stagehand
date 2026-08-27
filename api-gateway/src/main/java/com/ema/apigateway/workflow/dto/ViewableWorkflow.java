package com.ema.apigateway.workflow.dto;

import java.time.Instant;
import java.util.UUID;

public record ViewableWorkflow(
    UUID userId,
    String name,
    Instant createdAt,
    int version
) {}
