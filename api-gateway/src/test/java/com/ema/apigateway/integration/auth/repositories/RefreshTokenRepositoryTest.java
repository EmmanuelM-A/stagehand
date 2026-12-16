package com.ema.apigateway.integration.auth.repositories;

import com.ema.apigateway.support.AbstractPostgresTest;
import com.ema.apigateway.support.TestUsers;
import com.ema.apigateway.auth.entities.RefreshToken;
import com.ema.apigateway.auth.repositories.RefreshTokenRepository;
import com.ema.apigateway.exceptions.ConflictException;
import com.ema.apigateway.exceptions.DatabaseException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Transactional
@Tag("integration:db-repo")
class RefreshTokenRepositoryTest extends AbstractPostgresTest {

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
        RefreshToken saved = persistToken(TestUsers.persistUser(entityManager), "hash1");

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getTokenHash()).isEqualTo("hash1");
        assertThat(saved.isRevoked()).isFalse();
    }

    @Test
    void save_refresh_token_should_store_all_fields_in_database() {
        UUID userId = TestUsers.persistUser(entityManager);
        Instant expiresAt = Instant.now().plusSeconds(3600);
        RefreshToken saved = refreshTokenRepository.saveRefreshToken(
            new RefreshToken(userId, "fields-hash", expiresAt)
        );

        entityManager.flush();
        entityManager.clear();

        RefreshToken reloaded = entityManager.find(RefreshToken.class, saved.getId());

        assertThat(reloaded).isNotSameAs(saved);
        assertThat(reloaded.getUserId()).isEqualTo(userId);
        assertThat(reloaded.getTokenHash()).isEqualTo("fields-hash");
        assertThat(reloaded.getExpiresAt()).isCloseTo(expiresAt, org.assertj.core.api.Assertions.within(1, java.time.temporal.ChronoUnit.MILLIS));
        assertThat(reloaded.isRevoked()).isFalse();
    }

    @Test
    void save_refresh_token_with_duplicate_hash_should_throw_conflict_exception() {
        persistToken(TestUsers.persistUser(entityManager), "duplicate-hash");

        RefreshToken duplicate = new RefreshToken(
            TestUsers.persistUser(entityManager), "duplicate-hash", Instant.now().plusSeconds(3600)
        );

        assertThrows(ConflictException.class, () -> refreshTokenRepository.saveRefreshToken(duplicate));
    }

    @Test
    void save_refresh_token_that_is_already_persisted_should_throw_database_exception() {
        RefreshToken saved = persistToken(TestUsers.persistUser(entityManager), "detached-hash");
        entityManager.detach(saved);

        assertThrows(DatabaseException.class, () -> refreshTokenRepository.saveRefreshToken(saved));
    }

    @Test
    void save_refresh_token_with_null_token_should_throw_constraint_violation_exception() {
        assertThrows(ConstraintViolationException.class, () -> refreshTokenRepository.saveRefreshToken(null));
    }

    //////////////////////////////////////// findByTokenHash ////////////////////////////////////////

    @Test
    void find_by_token_hash_should_return_token() {
        RefreshToken saved = persistToken(TestUsers.persistUser(entityManager), "lookup-hash");

        Optional<RefreshToken> found = refreshTokenRepository.findByTokenHash("lookup-hash");

        assertThat(found).isPresent();
        assertThat(found.get().getId()).isEqualTo(saved.getId());
        assertThat(found.get().getTokenHash()).isEqualTo("lookup-hash");
    }

    @Test
    void find_by_token_hash_should_match_exact_hash_only() {
        persistToken(TestUsers.persistUser(entityManager), "first-hash");
        RefreshToken second = persistToken(TestUsers.persistUser(entityManager), "second-hash");

        Optional<RefreshToken> found = refreshTokenRepository.findByTokenHash("second-hash");

        assertThat(found).isPresent();
        assertThat(found.get().getId()).isEqualTo(second.getId());
    }

    @Test
    void find_by_token_hash_should_return_revoked_token() {
        RefreshToken saved = persistRevokedToken(TestUsers.persistUser(entityManager), "revoked-lookup-hash");

        Optional<RefreshToken> found = refreshTokenRepository.findByTokenHash("revoked-lookup-hash");

        assertThat(found).isPresent();
        assertThat(found.get().getId()).isEqualTo(saved.getId());
        assertThat(found.get().isRevoked()).isTrue();
    }

    @Test
    void find_by_token_hash_should_return_empty_for_unknown_hash() {
        Optional<RefreshToken> found = refreshTokenRepository.findByTokenHash("missing-hash");

        assertThat(found).isEmpty();
    }

    @Test
    void find_by_token_hash_with_null_hash_should_throw_constraint_violation_exception() {
        assertThrows(ConstraintViolationException.class, () -> refreshTokenRepository.findByTokenHash(null));
    }

    @Test
    void find_by_token_hash_with_blank_hash_should_throw_constraint_violation_exception() {
        assertThrows(ConstraintViolationException.class, () -> refreshTokenRepository.findByTokenHash("   "));
    }

    //////////////////////////////////////// revokeToken ////////////////////////////////////////

    @Test
    void revoke_token_should_set_revoked_and_return_true() {
        RefreshToken saved = persistToken(TestUsers.persistUser(entityManager), "revoke-hash");

        boolean revoked = refreshTokenRepository.revokeToken(saved.getId());

        assertThat(revoked).isTrue();
        assertThat(isRevokedInDatabase(saved.getId())).isTrue();
    }

    @Test
    void revoke_token_should_leave_other_tokens_of_same_user_active() {
        UUID userId = TestUsers.persistUser(entityManager);
        RefreshToken target = persistToken(userId, "target-token-hash");
        RefreshToken sibling = persistToken(userId, "sibling-token-hash");

        refreshTokenRepository.revokeToken(target.getId());

        assertThat(isRevokedInDatabase(target.getId())).isTrue();
        assertThat(isRevokedInDatabase(sibling.getId())).isFalse();
    }

    @Test
    void revoke_token_with_unknown_id_should_return_false() {
        boolean revoked = refreshTokenRepository.revokeToken(UUID.randomUUID());

        assertThat(revoked).isFalse();
    }

    @Test
    void revoke_token_that_is_already_revoked_should_return_false() {
        RefreshToken saved = persistRevokedToken(TestUsers.persistUser(entityManager), "already-revoked");

        boolean revoked = refreshTokenRepository.revokeToken(saved.getId());

        assertThat(revoked).isFalse();
    }

    @Test
    void revoke_token_twice_should_return_true_then_false() {
        RefreshToken saved = persistToken(TestUsers.persistUser(entityManager), "twice-hash");

        boolean first = refreshTokenRepository.revokeToken(saved.getId());
        boolean second = refreshTokenRepository.revokeToken(saved.getId());

        assertThat(first).isTrue();
        assertThat(second).isFalse();
    }

    @Test
    void revoke_token_with_null_id_should_throw_constraint_violation_exception() {
        assertThrows(ConstraintViolationException.class, () -> refreshTokenRepository.revokeToken(null));
    }

    //////////////////////////////////////// rotateToken and wasRotatedSince ////////////////////////////////////////

    @Test
    void rotate_token_should_revoke_it_and_record_when_it_was_rotated() {
        RefreshToken saved = persistToken(TestUsers.persistUser(entityManager), "rotate-hash");
        Instant rotatedAt = Instant.now();

        boolean rotated = refreshTokenRepository.rotateToken(saved.getId(), rotatedAt);

        assertThat(rotated).isTrue();
        assertThat(refreshTokenRepository.wasRotatedSince(saved.getId(), rotatedAt.minusSeconds(1))).isTrue();
        assertThat(isRevokedInDatabase(saved.getId())).isTrue();
    }

    @Test
    void rotate_token_that_is_already_revoked_should_return_false() {
        RefreshToken saved = persistRevokedToken(TestUsers.persistUser(entityManager), "rotate-revoked");

        boolean rotated = refreshTokenRepository.rotateToken(saved.getId(), Instant.now());

        assertThat(rotated).isFalse();
        assertThat(refreshTokenRepository.wasRotatedSince(saved.getId(), Instant.now().minusSeconds(60))).isFalse();
    }

    @Test
    void was_rotated_since_should_be_false_for_a_token_revoked_without_rotating_it() {
        RefreshToken saved = persistToken(TestUsers.persistUser(entityManager), "revoked-not-rotated");

        refreshTokenRepository.revokeToken(saved.getId());

        assertThat(refreshTokenRepository.wasRotatedSince(saved.getId(), Instant.now().minusSeconds(60))).isFalse();
    }

    @Test
    void was_rotated_since_should_be_false_when_the_token_was_rotated_earlier() {
        RefreshToken saved = persistToken(TestUsers.persistUser(entityManager), "rotated-earlier");
        Instant now = Instant.now();

        refreshTokenRepository.rotateToken(saved.getId(), now.minusSeconds(60));

        assertThat(refreshTokenRepository.wasRotatedSince(saved.getId(), now.minusSeconds(10))).isFalse();
    }

    //////////////////////////////////////// revokeAllTokensForUser (validation only) ////////////////////////////////////////

    @Test
    void revoke_all_tokens_for_user_with_null_id_should_throw_constraint_violation_exception() {
        assertThrows(ConstraintViolationException.class, () -> refreshTokenRepository.revokeAllTokensForUser(null));
    }
}