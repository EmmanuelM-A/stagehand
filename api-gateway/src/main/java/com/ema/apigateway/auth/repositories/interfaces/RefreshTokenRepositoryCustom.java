package com.ema.apigateway.auth.repositories.interfaces;

import com.ema.apigateway.auth.entities.RefreshToken;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface RefreshTokenRepositoryCustom {
    Optional<RefreshToken> findByTokenHash(@NotBlank String tokenHash);
    void revokeAllTokensForUser(@NotNull UUID userId);
    boolean revokeToken(@NotNull UUID refreshTokenId);
    boolean rotateToken(@NotNull UUID refreshTokenId, @NotNull Instant rotatedAt);
    boolean wasRotatedSince(@NotNull UUID refreshTokenId, @NotNull Instant since);
    RefreshToken saveRefreshToken(@NotNull RefreshToken refreshTokenData);
}
