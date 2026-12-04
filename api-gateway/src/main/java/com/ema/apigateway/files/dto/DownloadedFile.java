package com.ema.apigateway.files.dto;

import java.time.Instant;

public record DownloadedFile(
    String url,
    Instant expiresAt
) {}
