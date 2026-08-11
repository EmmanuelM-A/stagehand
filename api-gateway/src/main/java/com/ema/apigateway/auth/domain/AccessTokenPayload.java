package com.ema.apigateway.auth.domain;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record AccessTokenPayload(
    @NotNull UUID userId,
    @NotNull UserRole userRole,
    @NotNull String email
) {}
