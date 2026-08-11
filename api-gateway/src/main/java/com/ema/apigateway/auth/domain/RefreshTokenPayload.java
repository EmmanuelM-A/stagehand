package com.ema.apigateway.auth.domain;

import java.time.Instant;
import java.util.UUID;

public record RefreshTokenPayload(
    UUID userId,
    Instant expiresAt
) {}
