package com.ema.apigateway.auth.domain;

import java.util.UUID;

public record AccessTokenPayload(
    UUID userId,
    UserRole userRole,
    String email
) {
}
