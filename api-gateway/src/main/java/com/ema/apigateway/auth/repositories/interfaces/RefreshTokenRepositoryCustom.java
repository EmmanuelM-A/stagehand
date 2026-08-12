package com.ema.apigateway.auth.repositories.interfaces;

import com.ema.apigateway.auth.entities.RefreshToken;

import java.util.UUID;

public interface RefreshTokenRepositoryCustom {
    RefreshToken findByTokenHash(String tokenHash);
    void revokeAllTokensForUser(UUID userId);
    void revokeToken(UUID refreshTokenId);
}
