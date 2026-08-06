package com.ema.apigateway.auth.repositories;

import com.ema.apigateway.auth.domain.UserRole;
import com.ema.apigateway.auth.entities.User;
import com.ema.apigateway.auth.repositories.interfaces.UserRepository;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.test.context.TestPropertySource;
import org.springframework.dao.DataIntegrityViolationException;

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
@Tag("integration(db-repo:user)")
class UserRepositoryIntegrationTest {

    @Autowired
    private UserRepository userRepository;

    @Test
    void create_user_should_persist_and_assign_id() {
        User u = new User("create@example.com", "hash1", UserRole.USER, Instant.now());
        User saved = userRepository.save(u);
        assertThat(saved.getId()).isNotNull();
        Optional<User> found = userRepository.findById(saved.getId());
        assertThat(found).isPresent();
        assertThat(found.get().getEmail()).isEqualTo("create@example.com");
    }

    @Test
    void get_user_by_id_should_return_user() {
        User u = new User("get@example.com", "hash2", UserRole.USER, Instant.now());
        User saved = userRepository.save(u);
        Optional<User> found = userRepository.findById(saved.getId());
        assertThat(found).isPresent();
        assertThat(found.get().getEmail()).isEqualTo("get@example.com");
    }

    @Test
    void update_user_should_change_role_and_password_hash() {
        User u = new User("update@example.com", "oldhash", UserRole.USER, Instant.now());
        User saved = userRepository.save(u);

        saved.setPasswordHash("newhash");
        saved.setRole(UserRole.ADMIN);
        userRepository.saveAndFlush(saved);

        User updated = userRepository.findById(saved.getId()).orElseThrow();
        assertThat(updated.getPasswordHash()).isEqualTo("newhash");
        assertThat(updated.getRole()).isEqualTo(UserRole.ADMIN);
    }

    @Test
    void delete_user_should_remove_user() {
        User u = new User("delete@example.com", "hash", UserRole.USER, Instant.now());
        User saved = userRepository.save(u);
        UUID id = saved.getId();

        userRepository.deleteById(id);
        assertThat(userRepository.findById(id)).isEmpty();
    }

    @Test
    void create_user_with_duplicate_email_should_throw_data_integrity_violation() {
        User a = new User("dup@example.com", "h1", UserRole.USER, Instant.now());
        userRepository.saveAndFlush(a);

        User b = new User("dup@example.com", "h2", UserRole.USER, Instant.now());
        assertThrows(DataIntegrityViolationException.class, () -> userRepository.saveAndFlush(b));
    }

    @Test
    void find_by_id_should_return_empty_for_non_existing_ids() {
        assertThat(userRepository.findById(UUID.randomUUID())).isEmpty();
    }

    @Test
    void save_null_email_should_throw_data_integrity_violation() {
        User u = new User(null, "hash", UserRole.USER, Instant.now());
        assertThrows(DataIntegrityViolationException.class, () -> userRepository.saveAndFlush(u));
    }
}
