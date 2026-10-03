package com.ema.apigateway.auth.repositories.interfaces;

import com.ema.apigateway.auth.entities.RefreshToken;

import java.util.Optional;
import java.util.UUID;

public interface RefreshTokenRepositoryCustom {
    Optional<RefreshToken> findByTokenHash(String tokenHash);
    void revokeAllTokensForUser(UUID userId);
    boolean revokeToken(UUID refreshTokenId);
    RefreshToken saveRefreshToken(RefreshToken refreshTokenData);
}
