package com.ema.apigateway.integration.auth.services;

import com.ema.apigateway.support.AbstractPostgresTest;
import com.ema.apigateway.auth.domain.AccessTokenPayload;
import com.ema.apigateway.auth.domain.GeneratedToken;
import com.ema.apigateway.auth.domain.RefreshedTokens;
import com.ema.apigateway.auth.domain.ResultOfLogin;
import com.ema.apigateway.auth.domain.UserRole;
import com.ema.apigateway.auth.dto.LoginUser;
import com.ema.apigateway.auth.dto.RegisterUser;
import com.ema.apigateway.auth.dto.ViewableUser;
import com.ema.apigateway.auth.entities.RefreshToken;
import com.ema.apigateway.auth.entities.User;
import com.ema.apigateway.auth.repositories.RefreshTokenRepository;
import com.ema.apigateway.auth.repositories.UserRepository;
import com.ema.apigateway.auth.services.AuthService;
import com.ema.apigateway.auth.services.JwtService;
import com.ema.apigateway.auth.services.TokenService;
import com.ema.apigateway.auth.services.interfaces.PasswordEncoder;
import com.ema.apigateway.exceptions.ConflictException;
import com.ema.apigateway.exceptions.UnauthorizedException;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Integration tests for AuthService
 */
class AuthServiceTest extends AbstractPostgresTest {

    private static final String PASSWORD = "Str0ng!Pass";

    @Autowired private AuthService authService;
    @Autowired private UserRepository userRepository;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private JwtService jwtService;
    @Autowired private TokenService tokenService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private PlatformTransactionManager transactionManager;

    @AfterEach
    @SuppressWarnings("SqlWithoutWhere")
    void cleanUp() {
        jdbcTemplate.update("DELETE FROM refresh_tokens");
        jdbcTemplate.update("DELETE FROM users");
    }

    ///////////////////////////////////////////// HELPERS /////////////////////////////////////////////

    private ViewableUser givenRegisteredUser(String email) {
        return authService.register(new RegisterUser(email, PASSWORD));
    }

    private ResultOfLogin givenLoggedInUser(String email) {
        givenRegisteredUser(email);
        return authService.login(new LoginUser(email, PASSWORD));
    }

    private Optional<RefreshToken> storedTokenFor(String rawRefreshToken) {
        return refreshTokenRepository.findByTokenHash(tokenService.hashToken(rawRefreshToken));
    }

    private boolean isRevoked(String rawRefreshToken) {
        return storedTokenFor(rawRefreshToken).orElseThrow().isRevoked();
    }

    private long countTokensFor(UUID userId) {
        Long count = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM refresh_tokens WHERE user_id = ?", Long.class, userId
        );
        return count == null ? 0 : count;
    }

    private void expireStoredToken(String rawRefreshToken) {
        jdbcTemplate.update(
            "UPDATE refresh_tokens SET expires_at = ? WHERE token_hash = ?",
            Timestamp.from(Instant.now().minusSeconds(60)),
            tokenService.hashToken(rawRefreshToken)
        );
    }

    private void moveRotationPastGracePeriod(String rawRefreshToken) {
        jdbcTemplate.update(
            "UPDATE refresh_tokens SET rotated_at = ? WHERE token_hash = ?",
            Timestamp.from(Instant.now().minusSeconds(60)),
            tokenService.hashToken(rawRefreshToken)
        );
    }

    ///////////////////////////////////////////// REGISTER /////////////////////////////////////////////

    @Test
    void register_should_persist_the_user_and_return_a_viewable_user() {
        ViewableUser result = givenRegisteredUser("create@example.com");

        assertThat(result.id()).isNotNull();
        assertThat(result.email()).isEqualTo("create@example.com");
        assertThat(result.role()).isEqualTo(UserRole.USER);
        assertThat(result.createdAt()).isNotNull();

        Optional<User> persisted = userRepository.findUserByEmail("create@example.com");
        assertThat(persisted).isPresent();
        assertThat(persisted.get().getId()).isEqualTo(result.id());
    }

    @Test
    void register_should_store_a_hashed_password_never_the_plaintext() {
        givenRegisteredUser("hash@example.com");

        String storedHash = jdbcTemplate.queryForObject(
            "SELECT password_hash FROM users WHERE email = ?", String.class, "hash@example.com"
        );

        assertThat(storedHash).isNotNull();
        assertThat(storedHash).isNotEqualTo(PASSWORD);
        assertThat(storedHash).doesNotContain(PASSWORD);
        assertThat(storedHash).startsWith("$2"); // Bcrypt marker
        assertThat(passwordEncoder.matches(PASSWORD, storedHash)).isTrue();
    }

    @Test
    void register_should_produce_a_different_hash_for_the_same_password() {
        givenRegisteredUser("salt-one@example.com");
        givenRegisteredUser("salt-two@example.com");

        String first = jdbcTemplate.queryForObject(
            "SELECT password_hash FROM users WHERE email = ?", String.class, "salt-one@example.com"
        );
        String second = jdbcTemplate.queryForObject(
            "SELECT password_hash FROM users WHERE email = ?", String.class, "salt-two@example.com"
        );

        assertThat(first).isNotEqualTo(second);                        // per-user salting
    }

    @Test
    void register_should_default_the_role_to_user() {
        ViewableUser result = givenRegisteredUser("role@example.com");

        String storedRole = jdbcTemplate.queryForObject(
            "SELECT role FROM users WHERE id = ?", String.class, result.id()
        );

        assertThat(storedRole).isEqualTo(UserRole.USER.name());
    }

    @Test
    void register_should_store_the_email_in_lower_case() {
        ViewableUser result = givenRegisteredUser("Mixed.Case@Example.COM");

        String storedEmail = jdbcTemplate.queryForObject(
            "SELECT email FROM users WHERE id = ?", String.class, result.id()
        );

        assertThat(result.email()).isEqualTo("mixed.case@example.com");
        assertThat(storedEmail).isEqualTo("mixed.case@example.com");
    }

    @Test
    void register_with_an_existing_email_should_throw_conflict() {
        givenRegisteredUser("dup@example.com");

        assertThrows(
            ConflictException.class,
            () -> authService.register(new RegisterUser("dup@example.com", "An0ther!Pass"))
        );

        Long rows = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM users WHERE email = ?", Long.class, "dup@example.com"
        );
        assertThat(rows).isEqualTo(1L);
    }

    @Test
    void register_with_an_email_that_differs_only_by_case_should_throw_conflict() {
        givenRegisteredUser("case@example.com");

        assertThrows(
            ConflictException.class,
            () -> authService.register(new RegisterUser("CASE@example.com", "An0ther!Pass"))
        );

        Long rows = jdbcTemplate.queryForObject("SELECT count(*) FROM users", Long.class);
        assertThat(rows).isEqualTo(1L);
    }

    @Test
    void register_should_not_create_a_refresh_token() {
        ViewableUser result = givenRegisteredUser("no-session@example.com");

        assertThat(countTokensFor(result.id())).isZero();
    }

    @Test
    void register_with_null_data_should_throw_constraint_violation() {
        assertThrows(ConstraintViolationException.class, () -> authService.register(null));
    }

    ///////////////////////////////////////////// VALIDATION /////////////////////////////////////////////

    @ParameterizedTest
    @ValueSource(strings = {
        "Sh0rt!a",                  // 7 characters
        "ThisPassw0rd!IsWayTooLong", // 25 characters
        "passw0rd!",                // no uppercase letter
        "PASSW0RD!",                // no lowercase letter
        "Password!",                // no digit
        "Passw0rdd",                // no special character
        "Passw0rd#",                // special character outside the allowed set
        "Pass w0rd!",               // contains a space
        "   ",                      // blank
        ""                          // empty
    })
    void register_with_an_invalid_password_should_throw_constraint_violation_and_create_no_user(String password) {
        assertThrows(
            ConstraintViolationException.class,
            () -> authService.register(new RegisterUser("invalid-pw@example.com", password))
        );

        Long rows = jdbcTemplate.queryForObject("SELECT count(*) FROM users", Long.class);
        assertThat(rows).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "Passw0r!",             // exactly 8 characters
        "Passw0rd!Passw0rd!Pa"  // exactly 20 characters
    })
    void register_with_a_password_on_the_length_boundary_should_succeed(String password) {
        String email = "boundary-" + UUID.randomUUID() + "@example.com";

        ViewableUser result = authService.register(new RegisterUser(email, password));

        assertThat(result.id()).isNotNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "not-an-email",
        "missing@",
        "@example.com",
        "   ",
        ""
    })
    void register_with_an_invalid_email_should_throw_constraint_violation_and_create_no_user(String email) {
        assertThrows(
            ConstraintViolationException.class,
            () -> authService.register(new RegisterUser(email, PASSWORD))
        );

        Long rows = jdbcTemplate.queryForObject("SELECT count(*) FROM users", Long.class);
        assertThat(rows).isZero();
    }

    @Test
    void register_with_an_email_longer_than_255_characters_should_throw_constraint_violation() {
        String longEmail = "a".repeat(250) + "@example.com";

        assertThrows(
            ConstraintViolationException.class,
            () -> authService.register(new RegisterUser(longEmail, PASSWORD))
        );
    }

    @Test
    void register_with_null_fields_should_throw_constraint_violation() {
        assertThrows(
            ConstraintViolationException.class,
            () -> authService.register(new RegisterUser(null, null))
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {"   ", ""})
    void login_with_a_blank_email_should_throw_constraint_violation(String email) {
        assertThrows(
            ConstraintViolationException.class,
            () -> authService.login(new LoginUser(email, PASSWORD))
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {"   ", ""})
    void login_with_a_blank_password_should_throw_constraint_violation(String password) {
        assertThrows(
            ConstraintViolationException.class,
            () -> authService.login(new LoginUser("blank-pw@example.com", password))
        );
    }

    ///////////////////////////////////////////// LOGIN /////////////////////////////////////////////

    @Test
    void login_with_valid_credentials_should_return_the_user_and_both_tokens() {
        ViewableUser registered = givenRegisteredUser("login@example.com");

        ResultOfLogin result = authService.login(new LoginUser("login@example.com", PASSWORD));

        assertThat(result.user().id()).isEqualTo(registered.id());
        assertThat(result.user().email()).isEqualTo("login@example.com");
        assertThat(result.accessToken()).isNotBlank();
        assertThat(result.refreshToken()).isNotBlank();
    }

    @Test
    void login_with_a_different_email_casing_should_succeed() {
        ViewableUser registered = givenRegisteredUser("casing@example.com");

        ResultOfLogin result = authService.login(new LoginUser("CASING@Example.com", PASSWORD));

        assertThat(result.user().id()).isEqualTo(registered.id());
    }

    @Test
    void login_should_return_an_access_token_that_verifies_and_carries_the_user_claims() {
        ResultOfLogin result = givenLoggedInUser("access@example.com");

        AccessTokenPayload payload = jwtService.verifyAccessToken(result.accessToken());

        assertThat(payload.userId()).isEqualTo(result.user().id());
        assertThat(payload.email()).isEqualTo("access@example.com");
        assertThat(payload.userRole()).isEqualTo(UserRole.USER);
    }

    @Test
    void login_should_return_a_refresh_token_that_verifies_for_the_same_user() {
        ResultOfLogin result = givenLoggedInUser("refresh-jwt@example.com");

        UUID subject = jwtService.verifyRefreshToken(result.refreshToken());

        assertThat(subject).isEqualTo(result.user().id());
    }

    @Test
    void login_should_persist_the_hashed_refresh_token_and_never_the_raw_one() {
        ResultOfLogin result = givenLoggedInUser("stored@example.com");

        Optional<RefreshToken> stored = storedTokenFor(result.refreshToken());
        assertThat(stored).isPresent();
        assertThat(stored.get().getUserId()).isEqualTo(result.user().id());
        assertThat(stored.get().isRevoked()).isFalse();
        assertThat(stored.get().getExpiresAt()).isAfter(Instant.now());

        assertThat(refreshTokenRepository.findByTokenHash(result.refreshToken())).isEmpty();
    }

    @Test
    void login_with_an_unknown_email_should_throw_unauthorized() {
        assertThrows(
            UnauthorizedException.class,
            () -> authService.login(new LoginUser("nobody@example.com", PASSWORD))
        );
    }

    @Test
    void login_with_a_wrong_password_should_throw_unauthorized_and_issue_no_token() {
        ViewableUser registered = givenRegisteredUser("wrong-pw-count@example.com");

        assertThrows(
            UnauthorizedException.class,
            () -> authService.login(new LoginUser("wrong-pw-count@example.com", "not-the-password"))
        );

        assertThat(countTokensFor(registered.id())).isZero();
    }

    @Test
    void login_with_a_wrong_password_should_throw_the_same_status_as_an_unknown_email() {
        givenRegisteredUser("wrong-pw@example.com");

        UnauthorizedException wrongPassword = assertThrows(
            UnauthorizedException.class,
            () -> authService.login(new LoginUser("wrong-pw@example.com", "not-the-password"))
        );
        UnauthorizedException unknownEmail = assertThrows(
            UnauthorizedException.class,
            () -> authService.login(new LoginUser("nobody@example.com", PASSWORD))
        );

        assertThat(wrongPassword.getStatusCode()).isEqualTo(unknownEmail.getStatusCode()); // no user enumeration
    }

    @Test
    void login_twice_should_leave_two_active_sessions() {
        ResultOfLogin first = givenLoggedInUser("multi@example.com");
        ResultOfLogin second = authService.login(new LoginUser("multi@example.com", PASSWORD));

        assertThat(second.refreshToken()).isNotEqualTo(first.refreshToken());
        assertThat(countTokensFor(first.user().id())).isEqualTo(2L);
        assertThat(isRevoked(first.refreshToken())).isFalse();
        assertThat(isRevoked(second.refreshToken())).isFalse();
    }

    @Test
    void login_with_null_data_should_throw_constraint_violation() {
        assertThrows(ConstraintViolationException.class, () -> authService.login(null));
    }

    ///////////////////////////////////////////// LOGOUT /////////////////////////////////////////////

    @Test
    void logout_should_revoke_the_matching_token() {
        ResultOfLogin session = givenLoggedInUser("logout@example.com");

        authService.logout(session.user().id(), session.refreshToken());

        assertThat(isRevoked(session.refreshToken())).isTrue();
    }

    @Test
    void logout_should_leave_other_sessions_active() {
        ResultOfLogin first = givenLoggedInUser("logout-multi@example.com");
        ResultOfLogin second = authService.login(new LoginUser("logout-multi@example.com", PASSWORD));

        authService.logout(first.user().id(), first.refreshToken());

        assertThat(isRevoked(first.refreshToken())).isTrue();
        assertThat(isRevoked(second.refreshToken())).isFalse();
    }

    @Test
    void logout_with_a_null_token_should_do_nothing() {
        assertThatCode(() -> authService.logout(UUID.randomUUID(), null)).doesNotThrowAnyException();
    }

    @Test
    void logout_with_a_blank_token_should_do_nothing() {
        assertThatCode(() -> authService.logout(UUID.randomUUID(), "   ")).doesNotThrowAnyException();
    }

    @Test
    void logout_with_an_unknown_token_should_do_nothing() {
        ResultOfLogin session = givenLoggedInUser("unknown-logout@example.com");

        assertThatCode(() -> authService.logout(session.user().id(), "a-token-that-was-never-issued"))
            .doesNotThrowAnyException();

        assertThat(isRevoked(session.refreshToken())).isFalse();
    }

    @Test
    void logout_with_an_already_revoked_token_should_do_nothing() {
        ResultOfLogin session = givenLoggedInUser("double-logout@example.com");
        authService.logout(session.user().id(), session.refreshToken());

        assertThatCode(() -> authService.logout(session.user().id(), session.refreshToken()))
            .doesNotThrowAnyException();

        assertThat(isRevoked(session.refreshToken())).isTrue();
    }

    @Test
    void logout_should_not_revoke_other_users_tokens() {
        ResultOfLogin leaving = givenLoggedInUser("leaving@example.com");
        ResultOfLogin staying = givenLoggedInUser("staying@example.com");

        authService.logout(leaving.user().id(), leaving.refreshToken());

        assertThat(isRevoked(staying.refreshToken())).isFalse();
    }

    @Test
    void logout_with_another_users_refresh_token_should_throw_unauthorized_and_not_revoke_it() {
        ResultOfLogin userA = givenLoggedInUser("logout-cross-a@example.com");
        ResultOfLogin userB = givenLoggedInUser("logout-cross-b@example.com");

        assertThrows(
            UnauthorizedException.class,
            () -> authService.logout(userA.user().id(), userB.refreshToken())
        );

        assertThat(isRevoked(userB.refreshToken())).isFalse();
    }

    @Test
    void logout_with_another_users_token_should_not_revoke_any_of_either_users_tokens() {
        ResultOfLogin userA = givenLoggedInUser("logout-cross-none-a@example.com");
        ResultOfLogin userB = givenLoggedInUser("logout-cross-none-b@example.com");

        assertThrows(
            UnauthorizedException.class,
            () -> authService.logout(userA.user().id(), userB.refreshToken())
        );

        assertThat(isRevoked(userA.refreshToken())).isFalse();
        assertThat(isRevoked(userB.refreshToken())).isFalse();
    }

    @Test
    void logout_with_another_users_already_revoked_token_should_still_throw_unauthorized() {
        ResultOfLogin userA = givenLoggedInUser("logout-revoked-cross-a@example.com");
        ResultOfLogin userB = givenLoggedInUser("logout-revoked-cross-b@example.com");
        authService.logout(userB.user().id(), userB.refreshToken());

        assertThrows(
            UnauthorizedException.class,
            () -> authService.logout(userA.user().id(), userB.refreshToken())
        );
    }

    @Test
    void logout_with_a_random_user_id_and_a_valid_token_should_throw_unauthorized() {
        ResultOfLogin session = givenLoggedInUser("logout-random-user-id@example.com");

        assertThrows(
            UnauthorizedException.class,
            () -> authService.logout(UUID.randomUUID(), session.refreshToken())
        );

        assertThat(isRevoked(session.refreshToken())).isFalse();
    }

    @Test
    void logout_with_another_users_token_should_leave_the_owner_able_to_refresh() {
        ResultOfLogin userA = givenLoggedInUser("logout-refresh-a@example.com");
        ResultOfLogin userB = givenLoggedInUser("logout-refresh-b@example.com");

        assertThrows(
            UnauthorizedException.class,
            () -> authService.logout(userA.user().id(), userB.refreshToken())
        );

        RefreshedTokens refreshed = authService.refreshAccessToken(userB.refreshToken());
        assertThat(refreshed.accessToken()).isNotBlank();
    }

    @Test
    void logout_with_another_users_unknown_token_should_do_nothing() {
        ResultOfLogin userA = givenLoggedInUser("logout-unknown-cross-a@example.com");

        assertThatCode(() -> authService.logout(userA.user().id(), "never-issued-token"))
            .doesNotThrowAnyException();
    }

    @Test
    void logout_with_a_null_user_id_should_throw_constraint_violation() {
        ResultOfLogin session = givenLoggedInUser("logout-null-user-id@example.com");

        assertThrows(
            ConstraintViolationException.class,
            () -> authService.logout(null, session.refreshToken())
        );
    }

    ///////////////////////////////////////////// REFRESH ACCESS TOKEN /////////////////////////////////////////////

    @Test
    void refresh_with_a_valid_token_should_issue_a_new_access_token_and_a_new_refresh_token() {
        ResultOfLogin session = givenLoggedInUser("rotate@example.com");

        RefreshedTokens refreshed = authService.refreshAccessToken(session.refreshToken());

        assertThat(refreshed.accessToken()).isNotBlank();
        assertThat(refreshed.refreshToken()).isNotBlank();
        assertThat(refreshed.refreshToken()).isNotEqualTo(session.refreshToken());

        AccessTokenPayload payload = jwtService.verifyAccessToken(refreshed.accessToken());
        assertThat(payload.userId()).isEqualTo(session.user().id());
        assertThat(payload.email()).isEqualTo("rotate@example.com");
    }

    @Test
    void refresh_should_revoke_the_old_token_and_persist_the_new_one() {
        ResultOfLogin session = givenLoggedInUser("rotate-store@example.com");

        RefreshedTokens refreshed = authService.refreshAccessToken(session.refreshToken());

        assertThat(isRevoked(session.refreshToken())).isTrue();

        Optional<RefreshToken> stored = storedTokenFor(refreshed.refreshToken());
        assertThat(stored).isPresent();
        assertThat(stored.get().isRevoked()).isFalse();
        assertThat(countTokensFor(session.user().id())).isEqualTo(2L);
    }

    @Test
    void refresh_should_use_the_role_stored_in_the_database() {
        ResultOfLogin session = givenLoggedInUser("promoted@example.com");

        jdbcTemplate.update(
            "UPDATE users SET role = ? WHERE id = ?", UserRole.ADMIN.name(), session.user().id()
        );

        RefreshedTokens refreshed = authService.refreshAccessToken(session.refreshToken());

        assertThat(jwtService.verifyAccessToken(refreshed.accessToken()).userRole())
            .isEqualTo(UserRole.ADMIN);
    }

    @Test
    void refresh_should_work_repeatedly_down_a_rotation_chain() {
        ResultOfLogin session = givenLoggedInUser("chain@example.com");

        RefreshedTokens first = authService.refreshAccessToken(session.refreshToken());
        RefreshedTokens second = authService.refreshAccessToken(first.refreshToken());
        RefreshedTokens third = authService.refreshAccessToken(second.refreshToken());

        assertThat(third.accessToken()).isNotBlank();
        assertThat(isRevoked(first.refreshToken())).isTrue();
        assertThat(isRevoked(second.refreshToken())).isTrue();
        assertThat(isRevoked(third.refreshToken())).isFalse();
    }

    @Test
    void refresh_with_a_stored_token_past_its_expiry_should_be_rejected() {
        ResultOfLogin session = givenLoggedInUser("expired@example.com");

        // The JWT itself stays valid, so verifyRefreshToken passes and the
        // database expiry check is the branch under test.
        expireStoredToken(session.refreshToken());

        assertThrows(
            UnauthorizedException.class,
            () -> authService.refreshAccessToken(session.refreshToken())
        );

        assertThat(isRevoked(session.refreshToken())).isFalse();       // rejected, not consumed
        assertThat(countTokensFor(session.user().id())).isEqualTo(1L); // nothing new issued
    }

    @Test
    void refresh_with_a_valid_token_should_still_work_after_an_expired_one_was_rejected() {
        ResultOfLogin expiredSession = givenLoggedInUser("mixed@example.com");
        ResultOfLogin validSession = authService.login(new LoginUser("mixed@example.com", PASSWORD));

        expireStoredToken(expiredSession.refreshToken());

        assertThrows(
            UnauthorizedException.class,
            () -> authService.refreshAccessToken(expiredSession.refreshToken())
        );

        RefreshedTokens refreshed = authService.refreshAccessToken(validSession.refreshToken());

        assertThat(refreshed.accessToken()).isNotBlank();
        assertThat(jwtService.verifyAccessToken(refreshed.accessToken()).userId())
            .isEqualTo(validSession.user().id());
    }

    @Test
    void refresh_with_a_malformed_token_should_throw_unauthorized() {
        assertThrows(
            UnauthorizedException.class,
            () -> authService.refreshAccessToken("not-a-jwt")
        );
    }

    @Test
    void refresh_with_a_null_token_should_throw_unauthorized() {
        assertThrows(
            UnauthorizedException.class,
            () -> authService.refreshAccessToken(null)
        );
    }

    @Test
    void refresh_with_a_blank_token_should_throw_unauthorized() {
        assertThrows(
            UnauthorizedException.class,
            () -> authService.refreshAccessToken("   ")
        );
    }

    @Test
    void refresh_with_an_access_token_should_throw_unauthorized_and_leave_the_session_intact() {
        ResultOfLogin session = givenLoggedInUser("access-as-refresh@example.com");

        assertThrows(
            UnauthorizedException.class,
            () -> authService.refreshAccessToken(session.accessToken())
        );

        assertThat(isRevoked(session.refreshToken())).isFalse();
        assertThat(countTokensFor(session.user().id())).isEqualTo(1L);
    }

    @Test
    void refresh_with_a_valid_jwt_that_is_not_stored_should_throw_unauthorized() {
        ViewableUser user = givenRegisteredUser("orphan@example.com");
        GeneratedToken orphan = jwtService.generateRefreshToken(user.id());

        assertThrows(
            UnauthorizedException.class,
            () -> authService.refreshAccessToken(orphan.token())
        );
    }

    @Test
    void refresh_with_a_token_whose_subject_does_not_own_the_stored_row_should_throw_unauthorized() {
        ViewableUser owner = givenRegisteredUser("owner@example.com");
        ViewableUser other = givenRegisteredUser("other@example.com");

        // JWT is signed for "other", but the stored row belongs to "owner".
        // saveRefreshToken requires a transaction, so the insert runs inside a template.
        GeneratedToken mismatched = jwtService.generateRefreshToken(other.id());
        new TransactionTemplate(transactionManager).executeWithoutResult(status ->
            refreshTokenRepository.saveRefreshToken(new RefreshToken(
                owner.id(),
                tokenService.hashToken(mismatched.token()),
                mismatched.expiresAt()
            ))
        );

        assertThrows(
            UnauthorizedException.class,
            () -> authService.refreshAccessToken(mismatched.token())
        );
    }

    @Test
    void refresh_with_a_revoked_token_should_revoke_every_token_for_that_user() {
        ResultOfLogin first = givenLoggedInUser("reuse@example.com");
        ResultOfLogin second = authService.login(new LoginUser("reuse@example.com", PASSWORD));

        authService.logout(first.user().id(), first.refreshToken());

        assertThrows(
            UnauthorizedException.class,
            () -> authService.refreshAccessToken(first.refreshToken())
        );

        assertThat(isRevoked(first.refreshToken())).isTrue();
        assertThat(isRevoked(second.refreshToken())).isTrue();          // whole family killed
    }

    @Test
    void refresh_with_a_token_rotated_before_the_grace_period_should_revoke_every_token_for_that_user() {
        ResultOfLogin session = givenLoggedInUser("replay@example.com");
        RefreshedTokens rotated = authService.refreshAccessToken(session.refreshToken());
        moveRotationPastGracePeriod(session.refreshToken());

        assertThrows(
            UnauthorizedException.class,
            () -> authService.refreshAccessToken(session.refreshToken())
        );

        assertThat(isRevoked(rotated.refreshToken())).isTrue();         // the live token dies too
    }

    @Test
    void refresh_with_a_just_rotated_token_should_issue_a_fresh_pair_within_the_grace_period() {
        ResultOfLogin session = givenLoggedInUser("grace@example.com");
        RefreshedTokens rotated = authService.refreshAccessToken(session.refreshToken());

        RefreshedTokens reissued = authService.refreshAccessToken(session.refreshToken());

        assertThat(reissued.accessToken()).isNotBlank();
        assertThat(reissued.refreshToken()).isNotEqualTo(rotated.refreshToken());
        assertThat(isRevoked(reissued.refreshToken())).isFalse();
        assertThat(isRevoked(rotated.refreshToken())).isFalse();
    }

    @Test
    void refresh_with_a_token_revoked_by_logout_should_get_no_grace_period() {
        ResultOfLogin session = givenLoggedInUser("logout-grace@example.com");
        RefreshedTokens rotated = authService.refreshAccessToken(session.refreshToken());
        ResultOfLogin otherSession = authService.login(new LoginUser("logout-grace@example.com", PASSWORD));

        authService.logout(session.user().id(), rotated.refreshToken());

        assertThrows(
            UnauthorizedException.class,
            () -> authService.refreshAccessToken(rotated.refreshToken())
        );

        assertThat(isRevoked(otherSession.refreshToken())).isTrue();
    }

    @Test
    void refresh_within_the_grace_period_should_fail_once_reuse_detection_revoked_every_token() {
        ResultOfLogin session = givenLoggedInUser("family@example.com");
        authService.refreshAccessToken(session.refreshToken());

        ResultOfLogin stolen = authService.login(new LoginUser("family@example.com", PASSWORD));
        authService.logout(session.user().id(), stolen.refreshToken());
        assertThrows(
            UnauthorizedException.class,
            () -> authService.refreshAccessToken(stolen.refreshToken())
        );

        assertThrows(
            UnauthorizedException.class,
            () -> authService.refreshAccessToken(session.refreshToken())
        );
    }

    @Test
    void refresh_reuse_detection_should_not_touch_another_users_tokens() {
        ResultOfLogin victim = givenLoggedInUser("victim@example.com");
        ResultOfLogin bystander = givenLoggedInUser("bystander@example.com");

        authService.logout(victim.user().id(), victim.refreshToken());
        assertThrows(
            UnauthorizedException.class,
            () -> authService.refreshAccessToken(victim.refreshToken())
        );

        assertThat(isRevoked(bystander.refreshToken())).isFalse();
    }

    @Test
    void refresh_reuse_detection_should_still_allow_a_fresh_login_afterwards() {
        ResultOfLogin session = givenLoggedInUser("recover@example.com");
        authService.logout(session.user().id(), session.refreshToken());

        assertThrows(
            UnauthorizedException.class,
            () -> authService.refreshAccessToken(session.refreshToken())
        );

        ResultOfLogin newSession = authService.login(new LoginUser("recover@example.com", PASSWORD));
        RefreshedTokens refreshed = authService.refreshAccessToken(newSession.refreshToken());

        assertThat(refreshed.accessToken()).isNotBlank();
        assertThat(isRevoked(refreshed.refreshToken())).isFalse();
    }

    @Test
    void refresh_should_throw_when_the_user_no_longer_exists() {
        ResultOfLogin session = givenLoggedInUser("deleted@example.com");

        // The refresh_tokens foreign key has no cascade, so a user can only be deleted once their tokens are.
        jdbcTemplate.update("DELETE FROM refresh_tokens WHERE user_id = ?", session.user().id());
        jdbcTemplate.update("DELETE FROM users WHERE id = ?", session.user().id());

        assertThrows(
            UnauthorizedException.class,
            () -> authService.refreshAccessToken(session.refreshToken())
        );

        assertThat(jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM refresh_tokens WHERE user_id = ?", Long.class, session.user().id()
        )).isZero();
    }

    @Test
    void refresh_with_the_same_token_concurrently_should_give_both_requests_a_fresh_pair() throws Exception {
        ResultOfLogin session = givenLoggedInUser("race@example.com");

        int attempts = 2;
        ExecutorService executor = Executors.newFixedThreadPool(attempts);
        CountDownLatch ready = new CountDownLatch(attempts);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<RefreshedTokens>> futures = new ArrayList<>();

        try {
            for(int i = 0; i < attempts; i++) {
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    start.await();
                    return authService.refreshAccessToken(session.refreshToken());
                }));
            }

            ready.await();
            start.countDown();

            List<RefreshedTokens> successes = new ArrayList<>();

            for(Future<RefreshedTokens> future : futures) {
                successes.add(future.get(30, TimeUnit.SECONDS));
            }

            assertThat(successes).hasSize(2);
            assertThat(successes.get(0).refreshToken()).isNotEqualTo(successes.get(1).refreshToken());
            assertThat(successes).allSatisfy(tokens -> assertThat(isRevoked(tokens.refreshToken())).isFalse());
        } finally {
            executor.shutdownNow();
        }
    }

    ///////////////////////////////////////////// CURRENT USER /////////////////////////////////////////////

    @Test
    void get_current_user_should_return_the_same_user_details_as_login() {
        ResultOfLogin session = givenLoggedInUser("current-user@example.com");

        ViewableUser currentUser = authService.getCurrentUser(session.user().id());

        assertThat(currentUser).isEqualTo(session.user());
        assertThat(currentUser.email()).isEqualTo("current-user@example.com");
        assertThat(currentUser.role()).isEqualTo(UserRole.USER);
        assertThat(currentUser.createdAt()).isNotNull();
    }

    @Test
    void get_current_user_should_return_the_requested_user_only() {
        ViewableUser userA = givenRegisteredUser("current-user-a@example.com");
        ViewableUser userB = givenRegisteredUser("current-user-b@example.com");

        assertThat(authService.getCurrentUser(userA.id()).id()).isEqualTo(userA.id());
        assertThat(authService.getCurrentUser(userB.id()).id()).isEqualTo(userB.id());
    }

    @Test
    void get_current_user_should_use_the_role_stored_in_the_database() {
        ViewableUser user = givenRegisteredUser("current-user-promoted@example.com");

        jdbcTemplate.update("UPDATE users SET role = ? WHERE id = ?", UserRole.ADMIN.name(), user.id());

        assertThat(authService.getCurrentUser(user.id()).role()).isEqualTo(UserRole.ADMIN);
    }

    @Test
    void get_current_user_for_an_unknown_user_should_throw_unauthorized() {
        assertThrows(UnauthorizedException.class, () -> authService.getCurrentUser(UUID.randomUUID()));
    }

    @Test
    void get_current_user_for_a_deleted_user_should_throw_unauthorized() {
        ViewableUser user = givenRegisteredUser("current-user-deleted@example.com");

        jdbcTemplate.update("DELETE FROM users WHERE id = ?", user.id());

        assertThrows(UnauthorizedException.class, () -> authService.getCurrentUser(user.id()));
    }

    @Test
    void get_current_user_with_a_null_user_id_should_throw_constraint_violation() {
        assertThrows(ConstraintViolationException.class, () -> authService.getCurrentUser(null));
    }

    ///////////////////////////////////////////// LIFECYCLE /////////////////////////////////////////////

    @Test
    void full_lifecycle_register_login_refresh_logout() {
        ViewableUser registered = givenRegisteredUser("lifecycle@example.com");

        ResultOfLogin session = authService.login(new LoginUser("lifecycle@example.com", PASSWORD));
        assertThat(session.user().id()).isEqualTo(registered.id());

        RefreshedTokens refreshed = authService.refreshAccessToken(session.refreshToken());
        assertThat(isRevoked(session.refreshToken())).isTrue();
        assertThat(isRevoked(refreshed.refreshToken())).isFalse();

        authService.logout(session.user().id(), refreshed.refreshToken());
        assertThat(isRevoked(refreshed.refreshToken())).isTrue();

        assertThat(countTokensFor(registered.id())).isEqualTo(2L);
    }

    @Test
    void logging_out_should_prevent_a_subsequent_refresh() {
        ResultOfLogin session = givenLoggedInUser("logout-then-refresh@example.com");

        authService.logout(session.user().id(), session.refreshToken());

        assertThrows(
            UnauthorizedException.class,
            () -> authService.refreshAccessToken(session.refreshToken())
        );
    }
}