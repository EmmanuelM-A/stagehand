package com.ema.apigateway.workflow.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ViewableWorkflow(
    UUID id,
    UUID userId,
    String name,
    Instant createdAt,
    int version
) {}
