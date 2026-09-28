package com.ema.apigateway.integration.auth.services;

import com.ema.apigateway.auth.domain.AccessTokenPayload;
import com.ema.apigateway.auth.domain.GeneratedToken;
import com.ema.apigateway.auth.domain.RefreshedTokens;
import com.ema.apigateway.auth.domain.ResultOfLogin;
import com.ema.apigateway.auth.domain.UserRole;
import com.ema.apigateway.auth.dto.LoginRequest;
import com.ema.apigateway.auth.dto.RegisterRequest;
import com.ema.apigateway.auth.dto.ViewableUser;
import com.ema.apigateway.auth.entities.RefreshToken;
import com.ema.apigateway.auth.entities.User;
import com.ema.apigateway.auth.repositories.RefreshTokenRepository;
import com.ema.apigateway.auth.repositories.UserRepository;
import com.ema.apigateway.auth.services.AuthService;
import com.ema.apigateway.auth.services.JwtService;
import com.ema.apigateway.auth.services.TokenService;
import com.ema.apigateway.auth.services.interfaces.PasswordEncoder;
import com.ema.apigateway.exceptions.BadRequestException;
import com.ema.apigateway.exceptions.UnauthorizedException;
import com.ema.apigateway.exceptions.UnprocessableEntityException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Integration tests for AuthService
 */
@SpringBootTest
@ActiveProfiles("test")
class AuthServiceTest {

    private static final String PASSWORD = "correct-horse-battery-staple";

    @Autowired private AuthService authService;
    @Autowired private UserRepository userRepository;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private JwtService jwtService;
    @Autowired private TokenService tokenService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JdbcTemplate jdbcTemplate;

    @AfterEach
    @SuppressWarnings("SqlWithoutWhere")
    void cleanUp() {
        jdbcTemplate.update("DELETE FROM refresh_tokens");
        jdbcTemplate.update("DELETE FROM users");
    }

    ///////////////////////////////////////////// HELPERS /////////////////////////////////////////////

    private ViewableUser givenRegisteredUser(String email) {
        return authService.register(new RegisterRequest(email, PASSWORD));
    }

    private ResultOfLogin givenLoggedInUser(String email) {
        givenRegisteredUser(email);
        return authService.login(new LoginRequest(email, PASSWORD));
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
    void register_with_an_existing_email_should_throw_bad_request() {
        givenRegisteredUser("dup@example.com");

        assertThrows(
            BadRequestException.class,
            () -> authService.register(new RegisterRequest("dup@example.com", "another-password"))
        );

        Long rows = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM users WHERE email = ?", Long.class, "dup@example.com"
        );
        assertThat(rows).isEqualTo(1L);
    }

    @Test
    void register_should_not_create_a_refresh_token() {
        ViewableUser result = givenRegisteredUser("no-session@example.com");

        assertThat(countTokensFor(result.id())).isZero();
    }

    ///////////////////////////////////////////// LOGIN /////////////////////////////////////////////

    @Test
    void login_with_valid_credentials_should_return_the_user_and_both_tokens() {
        ViewableUser registered = givenRegisteredUser("login@example.com");

        ResultOfLogin result = authService.login(new LoginRequest("login@example.com", PASSWORD));

        assertThat(result.user().id()).isEqualTo(registered.id());
        assertThat(result.user().email()).isEqualTo("login@example.com");
        assertThat(result.accessToken()).isNotBlank();
        assertThat(result.refreshToken()).isNotBlank();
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
            () -> authService.login(new LoginRequest("nobody@example.com", PASSWORD))
        );

    }

    @Test
    void login_with_a_wrong_password_should_throw_the_same_error_as_an_unknown_email() {
        givenRegisteredUser("wrong-pw@example.com");

        UnauthorizedException wrongPassword = assertThrows(
            UnauthorizedException.class,
            () -> authService.login(new LoginRequest("wrong-pw@example.com", "not-the-password"))
        );
        UnauthorizedException unknownEmail = assertThrows(
            UnauthorizedException.class,
            () -> authService.login(new LoginRequest("nobody@example.com", PASSWORD))
        );

        assertThat(wrongPassword.getMessage()).isEqualTo(unknownEmail.getMessage());  // no user enumeration
    }

    @Test
    void login_twice_should_leave_two_active_sessions() {
        ResultOfLogin first = givenLoggedInUser("multi@example.com");
        ResultOfLogin second = authService.login(new LoginRequest("multi@example.com", PASSWORD));

        assertThat(second.refreshToken()).isNotEqualTo(first.refreshToken());
        assertThat(countTokensFor(first.user().id())).isEqualTo(2L);
        assertThat(isRevoked(first.refreshToken())).isFalse();
        assertThat(isRevoked(second.refreshToken())).isFalse();
    }

    ///////////////////////////////////////////// LOGOUT /////////////////////////////////////////////

    @Test
    void logout_should_revoke_the_matching_token() {
        ResultOfLogin session = givenLoggedInUser("logout@example.com");

        authService.logout(session.refreshToken());

        assertThat(isRevoked(session.refreshToken())).isTrue();
    }

    @Test
    void logout_should_leave_other_sessions_active() {
        ResultOfLogin first = givenLoggedInUser("logout-multi@example.com");
        ResultOfLogin second = authService.login(new LoginRequest("logout-multi@example.com", PASSWORD));

        authService.logout(first.refreshToken());

        assertThat(isRevoked(first.refreshToken())).isTrue();
        assertThat(isRevoked(second.refreshToken())).isFalse();
    }

    @Test
    void logout_with_a_null_token_should_do_nothing() {
        assertThatCode(() -> authService.logout(null)).doesNotThrowAnyException();
    }

    @Test
    void logout_with_a_blank_token_should_do_nothing() {
        assertThatCode(() -> authService.logout("   ")).doesNotThrowAnyException();
    }

    @Test
    void logout_with_an_unknown_token_should_do_nothing() {
        ResultOfLogin session = givenLoggedInUser("unknown-logout@example.com");

        assertThatCode(() -> authService.logout("a-token-that-was-never-issued"))
            .doesNotThrowAnyException();

        assertThat(isRevoked(session.refreshToken())).isFalse();
    }

    @Test
    void logout_with_an_already_revoked_token_should_do_nothing() {
        ResultOfLogin session = givenLoggedInUser("double-logout@example.com");
        authService.logout(session.refreshToken());

        assertThatCode(() -> authService.logout(session.refreshToken()))
            .doesNotThrowAnyException();

        assertThat(isRevoked(session.refreshToken())).isTrue();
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
        ResultOfLogin validSession = authService.login(new LoginRequest("mixed@example.com", PASSWORD));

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
    void refresh_with_a_malformed_token_should_throw_unprocessable_entity() {
        assertThrows(
            UnprocessableEntityException.class,
            () -> authService.refreshAccessToken("not-a-jwt")
        );
    }

    @Test
    void refresh_with_a_null_token_should_throw_unprocessable_entity() {
        assertThrows(
            UnprocessableEntityException.class,
            () -> authService.refreshAccessToken(null)
        );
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
        GeneratedToken mismatched = jwtService.generateRefreshToken(other.id());
        refreshTokenRepository.saveRefreshToken(new RefreshToken(
            owner.id(),
            tokenService.hashToken(mismatched.token()),
            mismatched.expiresAt()
        ));

        assertThrows(
            UnauthorizedException.class,
            () -> authService.refreshAccessToken(mismatched.token())
        );
    }

    @Test
    void refresh_with_a_revoked_token_should_revoke_every_token_for_that_user() {
        ResultOfLogin first = givenLoggedInUser("reuse@example.com");
        ResultOfLogin second = authService.login(new LoginRequest("reuse@example.com", PASSWORD));

        authService.logout(first.refreshToken());

        assertThrows(
            UnauthorizedException.class,
            () -> authService.refreshAccessToken(first.refreshToken())
        );

        assertThat(isRevoked(first.refreshToken())).isTrue();
        assertThat(isRevoked(second.refreshToken())).isTrue();          // whole family killed
    }

    @Test
    void refresh_with_an_already_rotated_token_should_revoke_every_token_for_that_user() {
        ResultOfLogin session = givenLoggedInUser("replay@example.com");
        RefreshedTokens rotated = authService.refreshAccessToken(session.refreshToken());

        assertThrows(
            UnauthorizedException.class,
            () -> authService.refreshAccessToken(session.refreshToken())
        );

        assertThat(isRevoked(rotated.refreshToken())).isTrue();         // the live token dies too
    }

    @Test
    void refresh_reuse_detection_should_not_touch_another_users_tokens() {
        ResultOfLogin victim = givenLoggedInUser("victim@example.com");
        ResultOfLogin bystander = givenLoggedInUser("bystander@example.com");

        authService.logout(victim.refreshToken());
        assertThrows(
            UnauthorizedException.class,
            () -> authService.refreshAccessToken(victim.refreshToken())
        );

        assertThat(isRevoked(bystander.refreshToken())).isFalse();
    }

    @Test
    void refresh_should_throw_when_the_user_no_longer_exists() {
        ResultOfLogin session = givenLoggedInUser("deleted@example.com");

        jdbcTemplate.update("DELETE FROM users WHERE id = ?", session.user().id());

        assertThrows(
            UnauthorizedException.class,
            () -> authService.refreshAccessToken(session.refreshToken())
        );

        assertThat(isRevoked(session.refreshToken())).isFalse(); // rolled back
    }

    ///////////////////////////////////////////// LIFECYCLE /////////////////////////////////////////////

    @Test
    void full_lifecycle_register_login_refresh_logout() {
        ViewableUser registered = givenRegisteredUser("lifecycle@example.com");

        ResultOfLogin session = authService.login(new LoginRequest("lifecycle@example.com", PASSWORD));
        assertThat(session.user().id()).isEqualTo(registered.id());

        RefreshedTokens refreshed = authService.refreshAccessToken(session.refreshToken());
        assertThat(isRevoked(session.refreshToken())).isTrue();
        assertThat(isRevoked(refreshed.refreshToken())).isFalse();

        authService.logout(refreshed.refreshToken());
        assertThat(isRevoked(refreshed.refreshToken())).isTrue();

        assertThat(countTokensFor(registered.id())).isEqualTo(2L);
    }

    @Test
    void logging_out_should_prevent_a_subsequent_refresh() {
        ResultOfLogin session = givenLoggedInUser("logout-then-refresh@example.com");

        authService.logout(session.refreshToken());

        assertThrows(
            UnauthorizedException.class,
            () -> authService.refreshAccessToken(session.refreshToken())
        );
    }
}