package com.ema.apigateway.auth.repositories.custom;

import com.ema.apigateway.auth.entities.RefreshToken;
import com.ema.apigateway.auth.repositories.interfaces.RefreshTokenRepositoryCustom;
import com.ema.apigateway.exceptions.ApiException;
import com.ema.apigateway.exceptions.ConflictException;
import com.ema.apigateway.exceptions.DatabaseException;
import com.ema.apigateway.exceptions.NotFoundException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.hibernate.exception.ConstraintViolationException;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public class RefreshTokenRepositoryImpl implements RefreshTokenRepositoryCustom {
    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public Optional<RefreshToken> findByTokenHash(String tokenHash) {
        try {
            return Optional.of(entityManager.createQuery(
                "SELECT refreshToken FROM RefreshToken refreshToken " +
                        "WHERE refreshToken.tokenHash = :tokenHash",
                RefreshToken.class
            ).setParameter("tokenHash", tokenHash).getSingleResult());
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst retrieving a refresh token by its hash",
                "REFRESH_TOKEN_LOOKUP_FAILED",
                e
            );
        }
    }

    @Override
    public void revokeAllTokensForUser(UUID userId) {
        try {
            entityManager.createQuery(
                "UPDATE RefreshToken token SET token.revoked = true " +
                    "WHERE token.userId = :userId AND token.revoked = false"
            ).setParameter("userId", userId).executeUpdate();

            entityManager.clear();
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst revoking tokens for the user",
                "TOKEN_REVOKE_FAILED",
                Map.of("userId", userId.toString()),
                e
            );
        }
    }

    @Override
    public void revokeToken(UUID refreshTokenId) {
        try {
            int updated = entityManager.createQuery(
                "UPDATE RefreshToken token SET token.revoked = true " +
                    "WHERE token.id = :id AND token.revoked = false"
            ).setParameter("id", refreshTokenId).executeUpdate();

            entityManager.clear();

            if (updated == 0) {
                throw new NotFoundException(
                    "Refresh token not found or already revoked",
                    "TOKEN_NOT_FOUND"
                );
            }
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst revoking the token",
                "TOKEN_REVOKE_FAILED",
                Map.of("tokenId", refreshTokenId.toString()),
                e
            );
        }
    }

    @Override
    public RefreshToken saveRefreshToken(RefreshToken refreshTokenData) {
        try {
            entityManager.persist(refreshTokenData);
            entityManager.flush();
            return refreshTokenData;
        } catch (ConstraintViolationException e) {
            throw new ConflictException(
                "This refresh token already exists",
                "TOKEN_ALREADY_EXISTS",
                e
            );
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst saving the refresh token",
                "TOKEN_SAVE_FAILED",
                e
            );
        }
    }
}
