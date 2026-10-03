package com.ema.apigateway.auth.repositories.custom;

import com.ema.apigateway.auth.entities.RefreshToken;
import com.ema.apigateway.auth.repositories.interfaces.RefreshTokenRepositoryCustom;
import com.ema.apigateway.exceptions.DatabaseException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
@Validated
public class RefreshTokenRepositoryImpl implements RefreshTokenRepositoryCustom {
    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public Optional<RefreshToken> findByTokenHash(@NotBlank String tokenHash) {
        try {
            return entityManager.createQuery(
                "SELECT refreshToken FROM RefreshToken refreshToken " +
                    "WHERE refreshToken.tokenHash = :tokenHash",
                RefreshToken.class
            ).setParameter("tokenHash", tokenHash).getResultList().stream().findFirst();
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst retrieving a refresh token by its hash",
                "REFRESH_TOKEN_LOOKUP_ERROR",
                e
            );
        }
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void revokeAllTokensForUser(@NotNull UUID userId) {
        try {
            entityManager.flush();
            entityManager.createQuery(
                "UPDATE RefreshToken token SET token.revoked = true " +
                    "WHERE token.userId = :userId AND token.revoked = false"
            ).setParameter("userId", userId).executeUpdate();
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst revoking tokens for the user",
                "TOKEN_REVOCATION_ERROR",
                Map.of("userId", userId.toString()),
                e
            );
        }
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean revokeToken(@NotNull UUID refreshTokenId) {
        try {
            int updated = entityManager.createQuery(
                "UPDATE RefreshToken token SET token.revoked = true " +
                    "WHERE token.id = :id AND token.revoked = false"
            ).setParameter("id", refreshTokenId).executeUpdate();

            return updated > 0;
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst revoking the token",
                "TOKEN_REVOCATION_ERROR",
                Map.of("tokenId", refreshTokenId.toString()),
                e
            );
        }
    }

    @Override
    public RefreshToken saveRefreshToken(@NotNull RefreshToken refreshTokenData) {
        try {
            entityManager.persist(refreshTokenData);
            entityManager.flush();
            return refreshTokenData;
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst saving the refresh token",
                "TOKEN_SAVE_ERROR",
                e
            );
        }
    }
}
