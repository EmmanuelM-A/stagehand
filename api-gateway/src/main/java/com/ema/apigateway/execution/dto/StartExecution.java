package com.ema.apigateway.execution.dto;

import java.util.UUID;

public record StartExecution(
    UUID fileId
) {}
