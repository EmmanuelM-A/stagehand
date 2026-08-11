package com.ema.apigateway.auth.repositories.interfaces;

import com.ema.apigateway.auth.entities.RefreshToken;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {
    public RefreshToken findByTokenHash(String tokenHash);
    public void revokeAllTokensForUser(UUID userId);
    public void revokeToken(UUID refreshTokenId);
}
