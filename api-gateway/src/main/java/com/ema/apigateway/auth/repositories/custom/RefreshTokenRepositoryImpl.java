package com.ema.apigateway.auth.repositories.custom;

import com.ema.apigateway.auth.entities.RefreshToken;
import com.ema.apigateway.auth.repositories.interfaces.RefreshTokenRepositoryCustom;
import com.ema.apigateway.exceptions.ConflictException;
import com.ema.apigateway.exceptions.DatabaseException;
import jakarta.persistence.EntityExistsException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.PersistenceException;
import org.hibernate.exception.ConstraintViolationException;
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
    public Optional<RefreshToken> findByTokenHash(String tokenHash) {
        try {
            return entityManager.createQuery(
                "SELECT refreshToken FROM RefreshToken refreshToken " +
                    "WHERE refreshToken.tokenHash = :tokenHash",
                RefreshToken.class
            ).setParameter("tokenHash", tokenHash)
             .setMaxResults(1)
             .getResultList()
             .stream()
             .findFirst();
        } catch (PersistenceException e) {
            throw new DatabaseException(
                "An error occurred whilst retrieving a refresh token by its hash",
                "REFRESH_TOKEN_LOOKUP_ERROR",
                e
            );
        }
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void revokeAllTokensForUser(UUID userId) {
        try {
            entityManager.createQuery(
                "UPDATE RefreshToken token SET token.revoked = true " +
                    "WHERE token.userId = :userId AND token.revoked = false"
            ).setParameter("userId", userId).executeUpdate();
        } catch (PersistenceException e) {
            throw new DatabaseException(
                "An error occurred whilst revoking tokens for the user",
                "TOKEN_REVOCATION_ERROR",
                e
            );
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean revokeToken(UUID refreshTokenId) {
        try {
            int updated = entityManager.createQuery(
                "UPDATE RefreshToken token SET token.revoked = true " +
                    "WHERE token.id = :id AND token.revoked = false"
            ).setParameter("id", refreshTokenId).executeUpdate();

            return updated > 0;
        } catch (PersistenceException e) {
            throw new DatabaseException(
                "An error occurred whilst revoking the token",
                "TOKEN_REVOCATION_ERROR",
                e
            );
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public RefreshToken saveRefreshToken(RefreshToken refreshTokenData) {
        try {
            entityManager.persist(refreshTokenData);
            entityManager.flush();
            return refreshTokenData;
        } catch (EntityExistsException e) {
            throw new ConflictException(
                "A refresh token with the same hash already exists",
                "REFRESH_TOKEN_DUPLICATE",
                e
            );
        } catch (PersistenceException e) {
            if(e.getCause() instanceof ConstraintViolationException) {
                throw new ConflictException(
                    "A refresh token with the same hash already exists",
                    "REFRESH_TOKEN_DUPLICATE",
                    e
                );
            }

            throw new DatabaseException(
                "An error occurred whilst saving the refresh token",
                "TOKEN_SAVE_ERROR",
                e
            );
        }
    }
}
