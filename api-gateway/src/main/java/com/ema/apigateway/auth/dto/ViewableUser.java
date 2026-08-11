package com.ema.apigateway.auth.dto;

import com.ema.apigateway.auth.domain.UserRole;

import java.time.Instant;
import java.util.UUID;

public record ViewableUser(
    UUID id,
    String email,
    UserRole role,
    Instant createdAt
) {}
