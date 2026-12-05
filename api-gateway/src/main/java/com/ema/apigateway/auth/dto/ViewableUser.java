package com.ema.apigateway.auth.dto;

import com.ema.apigateway.auth.domain.UserRole;
import com.ema.apigateway.auth.entities.User;

import java.time.Instant;
import java.util.UUID;

public record ViewableUser(
    UUID id,
    String email,
    UserRole role,
    Instant createdAt
) {
    public static ViewableUser toViewable(User user) {
        return new ViewableUser(
            user.getId(),
            user.getEmail(),
            user.getRole(),
            user.getCreatedAt()
        );
    }
}
