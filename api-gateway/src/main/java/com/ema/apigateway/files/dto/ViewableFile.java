package com.ema.apigateway.files.dto;

import java.time.Instant;
import java.util.UUID;

public record ViewableFile(
    UUID id,
    UUID userId,
    String originalFilename,
    String contentType,
    Instant uploadedAt
) {}
