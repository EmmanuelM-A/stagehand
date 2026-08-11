package com.ema.apigateway.auth.domain;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record RefreshTokenPayload(
    @NotNull UUID userId
) {}
