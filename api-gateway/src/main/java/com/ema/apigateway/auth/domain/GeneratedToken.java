package com.ema.apigateway.auth.domain;

import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.UUID;

public record GeneratedToken(
    @NotNull String token,
    @NotNull Instant expiresAt
) {}
