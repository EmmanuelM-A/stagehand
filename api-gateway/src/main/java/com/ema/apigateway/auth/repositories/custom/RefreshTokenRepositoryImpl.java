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
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
@Transactional
public class RefreshTokenRepositoryImpl implements RefreshTokenRepositoryCustom {
    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public Optional<RefreshToken> findByTokenHash(String tokenHash) {
        try {
            return entityManager.createQuery(
                "SELECT refreshToken FROM RefreshToken refreshToken " +
                    "WHERE refreshToken.tokenHash = :tokenHash",
                RefreshToken.class
            ).setParameter("tokenHash", tokenHash).getResultList().stream().findFirst();
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst retrieving a refresh token by its hash",
                "REFRESH_TOKEN_LOOKUP_FAILED",
                e
            );
        }
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void revokeAllTokensForUser(UUID userId) {
        try {
            entityManager.flush();
            entityManager.createQuery(
                "UPDATE RefreshToken token SET token.revoked = true " +
                    "WHERE token.userId = :userId AND token.revoked = false"
            ).setParameter("userId", userId).executeUpdate();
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

            if (updated == 1) {
                return;
            }

            Long existing = entityManager.createQuery(
                "SELECT count(token) FROM RefreshToken token WHERE token.id = :id", Long.class
            ).setParameter("id", refreshTokenId).getSingleResult();

            if (existing == 0) {
                throw new NotFoundException("Refresh token not found", "TOKEN_NOT_FOUND");
            }

            throw new ConflictException("Refresh token was already revoked", "TOKEN_ALREADY_REVOKED");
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
