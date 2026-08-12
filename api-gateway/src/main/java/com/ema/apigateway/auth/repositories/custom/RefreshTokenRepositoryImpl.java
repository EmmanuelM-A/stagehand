package com.ema.apigateway.auth.repositories.custom;

import com.ema.apigateway.auth.entities.RefreshToken;
import com.ema.apigateway.auth.repositories.interfaces.RefreshTokenRepositoryCustom;

import java.util.UUID;

public class RefreshTokenRepositoryImpl implements RefreshTokenRepositoryCustom {
    @Override
    public RefreshToken findByTokenHash(String tokenHash) {
        return null;
    }

    @Override
    public void revokeAllTokensForUser(UUID userId) {

    }

    @Override
    public void revokeToken(UUID refreshTokenId) {

    }
}
