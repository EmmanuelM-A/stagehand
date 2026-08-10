package com.ema.apigateway.auth.domain;

import java.util.UUID;

public record JwtPayload(
    UUID userId,
    UserRole userRole,
    String email
) {
}
