package com.ema.apigateway.auth.integration.repositories;

import com.ema.apigateway.auth.entities.RefreshToken;
import com.ema.apigateway.auth.repositories.RefreshTokenRepository;
import com.ema.apigateway.exceptions.ConflictException;
import com.ema.apigateway.exceptions.DatabaseException;
import com.ema.apigateway.exceptions.NotFoundException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class RefreshTokenRepositoryTest {

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @PersistenceContext
    private EntityManager entityManager;

    private RefreshToken persistToken(UUID userId, String tokenHash) {
        return refreshTokenRepository.saveRefreshToken(
            new RefreshToken(userId, tokenHash, Instant.now().plusSeconds(3600))
        );
    }

    private RefreshToken persistRevokedToken(UUID userId, String tokenHash) {
        RefreshToken saved = persistToken(userId, tokenHash);
        saved.setRevoked(true);
        entityManager.flush();
        return saved;
    }

    private boolean isRevokedInDatabase(UUID tokenId) {
        entityManager.flush();
        entityManager.clear();
        return refreshTokenRepository.findById(tokenId).orElseThrow().isRevoked();
    }

    //////////////////////////////////////// saveRefreshToken ////////////////////////////////////////

    @Test
    void save_refresh_token_should_persist_and_assign_id() {
        RefreshToken saved = persistToken(UUID.randomUUID(), "hash1");

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getTokenHash()).isEqualTo("hash1");
        assertThat(saved.isRevoked()).isFalse();
    }

    @Test
    void save_refresh_token_with_duplicate_hash_should_throw_conflict_exception() {
        persistToken(UUID.randomUUID(), "duplicate-hash");

        RefreshToken duplicate = new RefreshToken(
            UUID.randomUUID(), "duplicate-hash", Instant.now().plusSeconds(3600)
        );

        assertThrows(ConflictException.class, () -> refreshTokenRepository.saveRefreshToken(duplicate));
    }

    @Test
    void save_refresh_token_that_is_already_persisted_should_throw_database_exception() {
        RefreshToken saved = persistToken(UUID.randomUUID(), "detached-hash");
        entityManager.detach(saved);

        assertThrows(DatabaseException.class, () -> refreshTokenRepository.saveRefreshToken(saved));
    }

    //////////////////////////////////////// findByTokenHash ////////////////////////////////////////

    @Test
    void find_by_token_hash_should_return_token() {
        RefreshToken saved = persistToken(UUID.randomUUID(), "lookup-hash");

        Optional<RefreshToken> found = refreshTokenRepository.findByTokenHash("lookup-hash");

        assertThat(found).isPresent();
        assertThat(found.get().getId()).isEqualTo(saved.getId());
        assertThat(found.get().getTokenHash()).isEqualTo("lookup-hash");
    }

    @Test
    void find_by_token_hash_should_match_exact_hash_only() {
        persistToken(UUID.randomUUID(), "first-hash");
        RefreshToken second = persistToken(UUID.randomUUID(), "second-hash");

        Optional<RefreshToken> found = refreshTokenRepository.findByTokenHash("second-hash");

        assertThat(found).isPresent();
        assertThat(found.get().getId()).isEqualTo(second.getId());
    }

    @Test
    void find_by_token_hash_should_return_empty_for_unknown_hash() {
        Optional<RefreshToken> found = refreshTokenRepository.findByTokenHash("missing-hash");

        assertThat(found).isEmpty();
    }

    //////////////////////////////////////// revokeAllTokensForUser ////////////////////////////////////////

    @Test
    void revoke_all_tokens_for_user_should_revoke_every_active_token() {
        UUID userId = UUID.randomUUID();
        RefreshToken first = persistToken(userId, "user-hash-1");
        RefreshToken second = persistToken(userId, "user-hash-2");

        refreshTokenRepository.revokeAllTokensForUser(userId);

        assertThat(isRevokedInDatabase(first.getId())).isTrue();
        assertThat(isRevokedInDatabase(second.getId())).isTrue();
    }

    @Test
    void revoke_all_tokens_for_user_should_leave_other_users_tokens_active() {
        UUID targetUser = UUID.randomUUID();
        UUID otherUser = UUID.randomUUID();
        RefreshToken target = persistToken(targetUser, "target-hash");
        RefreshToken other = persistToken(otherUser, "other-hash");

        refreshTokenRepository.revokeAllTokensForUser(targetUser);

        assertThat(isRevokedInDatabase(target.getId())).isTrue();
        assertThat(isRevokedInDatabase(other.getId())).isFalse();
    }

    @Test
    void revoke_all_tokens_for_user_with_no_active_tokens_should_not_throw() {
        UUID userId = UUID.randomUUID();
        persistRevokedToken(userId, "already-revoked-hash");

        assertDoesNotThrow(() -> refreshTokenRepository.revokeAllTokensForUser(userId));
    }

    //////////////////////////////////////// revokeToken ////////////////////////////////////////

    @Test
    void revoke_token_should_set_revoked() {
        RefreshToken saved = persistToken(UUID.randomUUID(), "revoke-hash");

        refreshTokenRepository.revokeToken(saved.getId());

        assertThat(isRevokedInDatabase(saved.getId())).isTrue();
    }

    @Test
    void revoke_token_with_unknown_id_should_throw_not_found_exception() {
        assertThrows(NotFoundException.class, () -> refreshTokenRepository.revokeToken(UUID.randomUUID()));
    }

    @Test
    void revoke_token_that_is_already_revoked_should_throw_conflict_exception() {
        RefreshToken saved = persistRevokedToken(UUID.randomUUID(), "already-revoked");

        assertThrows(ConflictException.class, () -> refreshTokenRepository.revokeToken(saved.getId()));
    }
}