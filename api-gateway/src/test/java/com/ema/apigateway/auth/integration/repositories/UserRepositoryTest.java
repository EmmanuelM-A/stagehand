package com.ema.apigateway.auth.integration.repositories;

import com.ema.apigateway.auth.domain.UserRole;
import com.ema.apigateway.auth.entities.User;
import com.ema.apigateway.auth.repositories.UserRepository;
import com.ema.apigateway.exceptions.ConflictException;
import com.ema.apigateway.exceptions.DatabaseException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.test.context.TestPropertySource;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
@Transactional
@ActiveProfiles("test")
@Tag("integration:db-repo")
class UserRepositoryTest {

    @Autowired
    private UserRepository userRepository;

    @PersistenceContext
    private EntityManager entityManager;

    //////////////////////////////////////// saveUser ////////////////////////////////////////

    @Test
    void save_user_should_persist_and_assign_id() {
        User u = new User("create@example.com", "hash1", UserRole.USER);
        User saved = userRepository.saveUser(u);

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getEmail()).isEqualTo("create@example.com");
        assertThat(saved.getRole()).isEqualTo(UserRole.USER);
    }

    @Test
    void save_user_with_duplicate_email_should_throw_conflict_exception() {
        userRepository.saveUser(new User("dup@example.com", "h1", UserRole.USER));

        User duplicate = new User("dup@example.com", "h2", UserRole.USER);
        assertThrows(ConflictException.class, () -> userRepository.saveUser(duplicate));
    }

    @Test
    void save_user_that_is_already_persisted_should_throw_database_exception() {
        User saved = userRepository.saveUser(new User("detached@example.com", "hash", UserRole.USER));
        entityManager.detach(saved);

        assertThrows(DatabaseException.class, () -> userRepository.saveUser(saved));
    }

    //////////////////////////////////////// findUserById ////////////////////////////////////////

    @Test
    void find_user_by_id_should_return_user() {
        User saved = userRepository.saveUser(new User("get@example.com", "hash2", UserRole.USER));

        Optional<User> found = userRepository.findUserById(saved.getId());

        assertThat(found).isPresent();
        assertThat(found.get().getId()).isEqualTo(saved.getId());
        assertThat(found.get().getEmail()).isEqualTo("get@example.com");
    }

    @Test
    void find_user_by_id_should_return_empty_for_unknown_id() {
        Optional<User> found = userRepository.findUserById(UUID.randomUUID());

        assertThat(found).isEmpty();
    }

    @Test
    void find_user_by_id_with_null_id_should_throw_database_exception() {
        assertThrows(DatabaseException.class, () -> userRepository.findUserById(null));
    }

    //////////////////////////////////////// findUserByEmail ////////////////////////////////////////

    @Test
    void find_user_by_email_should_return_user() {
        User saved = userRepository.saveUser(new User("lookup@example.com", "hash3", UserRole.ADMIN));

        Optional<User> found = userRepository.findUserByEmail("lookup@example.com");

        assertThat(found).isPresent();
        assertThat(found.get().getId()).isEqualTo(saved.getId());
        assertThat(found.get().getRole()).isEqualTo(UserRole.ADMIN);
    }

    @Test
    void find_user_by_email_should_match_exact_address_only() {
        userRepository.saveUser(new User("first@example.com", "h1", UserRole.USER));
        User second = userRepository.saveUser(new User("second@example.com", "h2", UserRole.USER));

        Optional<User> found = userRepository.findUserByEmail("second@example.com");

        assertThat(found).isPresent();
        assertThat(found.get().getId()).isEqualTo(second.getId());
    }

    @Test
    void find_user_by_email_should_return_empty_for_unknown_email() {
        Optional<User> found = userRepository.findUserByEmail("missing@example.com");

        assertThat(found).isEmpty();
    }
}