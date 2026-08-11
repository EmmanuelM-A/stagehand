package com.ema.apigateway.auth.domain;

import jakarta.validation.constraints.NotNull;

public record RefreshedTokens(
    @NotNull String accessToken,
    @NotNull String refreshToken
) {}
