package com.ema.apigateway.auth.domain;

import java.time.Instant;

public record GeneratedRefreshToken(
    String rawRefreshToken,
    Instant expiresAt
) {}
