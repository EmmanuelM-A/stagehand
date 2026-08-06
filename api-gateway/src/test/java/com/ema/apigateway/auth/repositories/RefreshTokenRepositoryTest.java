package com.ema.apigateway.auth.repositories;

import com.ema.apigateway.auth.entities.RefreshToken;
import com.ema.apigateway.auth.repositories.interfaces.RefreshTokenRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
@Transactional
@TestPropertySource(properties = {
        "spring.flyway.enabled=false",
        "spring.datasource.url=jdbc:h2:mem:testdb;DB_CLOSE_DELAY=-1",
        "spring.datasource.driverClassName=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class RefreshTokenRepositoryTest {

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    private RefreshToken newToken(UUID userId, String tokenHash, Instant expiresAt, boolean revoked) {
        try {
            Constructor<RefreshToken> c = RefreshToken.class.getDeclaredConstructor();
            c.setAccessible(true);
            RefreshToken t = c.newInstance();
            setField(t, "userId", userId);
            setField(t, "tokenHash", tokenHash);
            setField(t, "expiresAt", expiresAt);
            t.setRevoked(revoked);
            return t;
        } catch (Exception ex) {
            throw new RuntimeException(ex);
        }
    }

    private void setField(Object target, String fieldName, Object value) throws Exception {
        Field f = target.getClass().getDeclaredField(fieldName);
        f.setAccessible(true);
        f.set(target, value);
    }

    @Test
    void create_token_should_persist_and_assign_id() {
        RefreshToken t = newToken(UUID.randomUUID(), "hash1", Instant.now().plusSeconds(3600), false);
        RefreshToken saved = refreshTokenRepository.save(t);
        assertThat(saved.getId()).isNotNull();
        Optional<RefreshToken> found = refreshTokenRepository.findById(saved.getId());
        assertThat(found).isPresent();
        assertThat(found.get().getTokenHash()).isEqualTo("hash1");
    }

    @Test
    void get_token_by_id_should_return_token() {
        RefreshToken t = newToken(UUID.randomUUID(), "hash2", Instant.now().plusSeconds(3600), false);
        RefreshToken saved = refreshTokenRepository.save(t);
        Optional<RefreshToken> found = refreshTokenRepository.findById(saved.getId());
        assertThat(found).isPresent();
        assertThat(found.get().isRevoked()).isFalse();
    }

    @Test
    void update_token_should_set_revoked() {
        RefreshToken t = newToken(UUID.randomUUID(), "hash3", Instant.now().plusSeconds(3600), false);
        RefreshToken saved = refreshTokenRepository.save(t);

        saved.setRevoked(true);
        refreshTokenRepository.saveAndFlush(saved);

        RefreshToken updated = refreshTokenRepository.findById(saved.getId()).orElseThrow();
        assertThat(updated.isRevoked()).isTrue();
    }

    @Test
    void delete_token_should_remove() {
        RefreshToken t = newToken(UUID.randomUUID(), "hash4", Instant.now().plusSeconds(3600), false);
        RefreshToken saved = refreshTokenRepository.save(t);
        UUID id = saved.getId();

        refreshTokenRepository.deleteById(id);
        assertThat(refreshTokenRepository.findById(id)).isEmpty();
    }

    @Test
    void create_token_with_null_user_id_should_throw_data_integrity_violation() {
        RefreshToken t = newToken(null, "hash5", Instant.now().plusSeconds(3600), false);
        assertThrows(DataIntegrityViolationException.class, () -> refreshTokenRepository.saveAndFlush(t));
    }

    @Test
    void find_by_id_should_return_empty_for_non_existing_ids() {
        assertThat(refreshTokenRepository.findById(UUID.randomUUID())).isEmpty();
    }

    @Test
    void create_token_with_null_token_hash_should_throw_data_integrity_violation() {
        RefreshToken t = newToken(UUID.randomUUID(), null, Instant.now().plusSeconds(3600), false);
        assertThrows(DataIntegrityViolationException.class, () -> refreshTokenRepository.saveAndFlush(t));
    }
}
