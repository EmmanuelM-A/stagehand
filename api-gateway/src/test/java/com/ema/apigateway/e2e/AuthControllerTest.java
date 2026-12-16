package com.ema.apigateway.e2e;

import com.ema.apigateway.support.AbstractPostgresTest;
import com.ema.apigateway.auth.domain.AccessTokenPayload;
import com.ema.apigateway.auth.entities.RefreshToken;
import com.ema.apigateway.auth.repositories.RefreshTokenRepository;
import com.ema.apigateway.auth.services.JwtService;
import com.ema.apigateway.auth.services.TokenService;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;

/**
 * End-to-end tests for AuthController.
 * Requests run through the real servlet stack: Spring Security's filter chain,
 * AuthenticationFilter, the controller, the service, and Postgres.
 * The class has no test-managed transaction, so every request commits for real.
 */
@AutoConfigureMockMvc
class AuthControllerTest extends AbstractPostgresTest {

    private static final String PASSWORD = "P@ssword123";
    private static final String COOKIE = "stagehand_refresh_token";
    private static final String COOKIE_PATH = "/api/v1/auth";
    private static final String PROTECTED_ENDPOINT = "/api/v1/auth/logout";
    private static final String ME_ENDPOINT = "/api/v1/auth/me";
    private static final int REFRESH_COOKIE_MAX_AGE_SECONDS = 7 * 24 * 60 * 60; // refresh-token-expiry-days: 7

    @Autowired private MockMvc mockMvc;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private JwtService jwtService;
    @Autowired private TokenService tokenService;
    @Autowired private JdbcTemplate jdbcTemplate;

    @AfterEach
    @SuppressWarnings("SqlWithoutWhere")
    void cleanUp() {
        jdbcTemplate.update("DELETE FROM refresh_tokens");
        jdbcTemplate.update("DELETE FROM users");
    }

    // HELPERS

    private String body(String email, String password) {
        return """
            { "email": "%s", "password": "%s" }
            """.formatted(email, password);
    }

    private MvcResult register(String email) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(email, PASSWORD)))
            .andReturn();
    }

    private MvcResult loginAgain(String email) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(email, PASSWORD)))
            .andExpect(status().isOk())
            .andReturn();
    }

    private MvcResult login(String email) throws Exception {
        register(email);
        return loginAgain(email);
    }

    private MvcResult refreshOk(String rawRefreshToken) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/refresh-token")
                .cookie(refreshCookie(rawRefreshToken)))
            .andExpect(status().isOk())
            .andReturn();
    }

    private Cookie refreshCookie(String value) {
        return new Cookie(COOKIE, value);
    }

    private String setCookieHeader(MvcResult result) {
        return result.getResponse().getHeaders("Set-Cookie").stream()
            .filter(header -> header.startsWith(COOKIE + "="))
            .findFirst()
            .orElseThrow(() -> new AssertionError("No Set-Cookie header for " + COOKIE));
    }

    private String refreshTokenFrom(MvcResult result) {
        String header = setCookieHeader(result);
        String value = header.substring((COOKIE + "=").length());
        int end = value.indexOf(';');
        return end >= 0 ? value.substring(0, end) : value;
    }

    private String accessTokenFrom(MvcResult result) throws Exception {
        return JsonPath.read(result.getResponse().getContentAsString(), "$.data.accessToken");
    }

    private UUID userIdFrom(MvcResult loginResult) throws Exception {
        String id = JsonPath.read(loginResult.getResponse().getContentAsString(), "$.data.user.id");
        return UUID.fromString(id);
    }

    private String authHeaderFor(MvcResult result) throws Exception {
        return "Bearer " + accessTokenFrom(result);
    }

    private Optional<RefreshToken> storedTokenFor(String rawRefreshToken) {
        return refreshTokenRepository.findByTokenHash(tokenService.hashToken(rawRefreshToken));
    }

    private boolean isRevoked(String rawRefreshToken) {
        return storedTokenFor(rawRefreshToken).orElseThrow().isRevoked();
    }

    private long countUsers() {
        Long count = jdbcTemplate.queryForObject("SELECT count(*) FROM users", Long.class);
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

    // REGISTER

    @Test
    void register_should_return_the_created_user() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body("e2e-register@example.com", PASSWORD)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.id").isNotEmpty())
            .andExpect(jsonPath("$.data.email").value("e2e-register@example.com"))
            .andExpect(jsonPath("$.data.role").value("USER"))
            .andExpect(jsonPath("$.data.createdAt").isNotEmpty());
    }

    @Test
    void register_should_store_the_email_in_lower_case() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body("E2E-Mixed@Example.COM", PASSWORD)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.email").value("e2e-mixed@example.com"));
    }

    @Test
    void register_should_store_a_hashed_password_never_the_plaintext() throws Exception {
        register("e2e-hash@example.com");

        String storedHash = jdbcTemplate.queryForObject(
            "SELECT password_hash FROM users WHERE email = ?", String.class, "e2e-hash@example.com"
        );

        assertThat(storedHash)
            .isNotNull()
            .isNotEqualTo(PASSWORD)
            .doesNotContain(PASSWORD)
            .startsWith("$2");
    }

    @Test
    void register_response_should_not_leak_the_password_or_its_hash() throws Exception {
        MvcResult result = register("e2e-leak@example.com");
        String responseBody = result.getResponse().getContentAsString();

        assertThat(responseBody)
            .doesNotContain(PASSWORD)
            .doesNotContain("passwordHash")
            .doesNotContain("password_hash");
    }

    @Test
    void register_should_not_set_a_refresh_token_cookie() throws Exception {
        MvcResult result = register("e2e-nocookie@example.com");

        assertThat(result.getResponse().getHeaders("Set-Cookie"))
            .noneMatch(header -> header.startsWith(COOKIE + "="));
    }

    @Test
    void register_with_a_duplicate_email_should_return_409() throws Exception {
        register("e2e-dup@example.com");

        mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body("e2e-dup@example.com", PASSWORD)))
            .andExpect(status().isConflict());

        assertThat(countUsers()).isEqualTo(1L);
    }

    @Test
    void register_with_an_email_that_differs_only_by_case_should_return_409() throws Exception {
        register("e2e-case@example.com");

        mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body("E2E-CASE@example.com", PASSWORD)))
            .andExpect(status().isConflict());

        assertThat(countUsers()).isEqualTo(1L);
    }

    @Test
    void register_with_an_invalid_body_should_return_400() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "email": "not-an-email", "password": "x" }
                    """))
            .andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "Sh0rt!a",                   // 7 characters
        "ThisPassw0rd!IsWayTooLong", // 25 characters
        "passw0rd!",                 // no uppercase letter
        "PASSW0RD!",                 // no lowercase letter
        "Password!",                 // no digit
        "Passw0rdd",                 // no special character
        "Passw0rd#",                 // special character outside the allowed set
        "   ",
        ""
    })
    void register_with_an_invalid_password_should_return_400_and_create_no_user(String password)
        throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body("e2e-badpw-register@example.com", password)))
            .andExpect(status().isBadRequest());

        assertThat(countUsers()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"not-an-email", "missing@", "@example.com", "   ", ""})
    void register_with_an_invalid_email_should_return_400_and_create_no_user(String email)
        throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(email, PASSWORD)))
            .andExpect(status().isBadRequest());

        assertThat(countUsers()).isZero();
    }

    @Test
    void register_with_missing_fields_should_return_400() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().isBadRequest());
    }

    @Test
    void register_with_malformed_json_should_return_400() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{ \"email\": "))
            .andExpect(status().isBadRequest());
    }

    @Test
    void register_with_an_empty_body_should_return_400() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON))
            .andExpect(status().isBadRequest());
    }

    @Test
    void register_with_a_non_json_content_type_should_return_415() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.TEXT_PLAIN)
                .content(body("e2e-text@example.com", PASSWORD)))
            .andExpect(status().isUnsupportedMediaType());
    }

    @Test
    void register_with_a_get_request_should_return_405() throws Exception {
        mockMvc.perform(get("/api/v1/auth/register"))
            .andExpect(status().isMethodNotAllowed());
    }

    // LOGIN

    @Test
    void login_should_return_a_valid_access_token_and_the_user() throws Exception {
        register("e2e-login@example.com");

        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body("e2e-login@example.com", PASSWORD)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
            .andExpect(jsonPath("$.data.user.email").value("e2e-login@example.com"))
            .andReturn();

        AccessTokenPayload payload = jwtService.verifyAccessToken(accessTokenFrom(result));
        assertThat(payload.email()).isEqualTo("e2e-login@example.com");
        assertThat(payload.userId()).isNotNull();
    }

    @Test
    void login_with_a_different_email_casing_should_return_200() throws Exception {
        register("e2e-login-case@example.com");

        mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body("E2E-Login-CASE@Example.com", PASSWORD)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.user.email").value("e2e-login-case@example.com"));
    }

    @Test
    void login_should_return_a_valid_refresh_token_in_a_hardened_cookie() throws Exception {
        MvcResult result = login("e2e-cookie@example.com");

        String header = setCookieHeader(result);
        assertThat(header)
            .contains("HttpOnly")
            .contains("Secure")
            .contains("Path=" + COOKIE_PATH)
            .contains("SameSite=Strict");

        String rawRefreshToken = refreshTokenFrom(result);
        assertThat(rawRefreshToken).isNotBlank();
        assertThat(jwtService.verifyRefreshToken(rawRefreshToken)).isNotNull();

        Optional<RefreshToken> stored = storedTokenFor(rawRefreshToken);
        assertThat(stored).isPresent();
        assertThat(stored.get().isRevoked()).isFalse();
    }

    @Test
    void login_should_set_the_cookie_lifetime_from_the_refresh_token_expiry_setting() throws Exception {
        register("e2e-cookie-age@example.com");

        mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body("e2e-cookie-age@example.com", PASSWORD)))
            .andExpect(status().isOk())
            .andExpect(cookie().maxAge(COOKIE, REFRESH_COOKIE_MAX_AGE_SECONDS));
    }

    @Test
    void login_should_not_return_the_refresh_token_in_the_response_body() throws Exception {
        MvcResult result = login("e2e-nobody@example.com");

        String rawRefreshToken = refreshTokenFrom(result);
        String responseBody = result.getResponse().getContentAsString();

        assertThat(responseBody)
            .doesNotContain(rawRefreshToken)
            .doesNotContain("refreshToken");
    }

    @Test
    void login_response_should_not_be_cacheable() throws Exception {
        MvcResult result = login("e2e-nostore@example.com");

        assertThat(result.getResponse().getHeader("Cache-Control")).contains("no-store");
    }

    @Test
    void login_twice_should_create_two_independent_sessions() throws Exception {
        MvcResult first = login("e2e-two-sessions@example.com");
        MvcResult second = loginAgain("e2e-two-sessions@example.com");

        String firstToken = refreshTokenFrom(first);
        String secondToken = refreshTokenFrom(second);

        assertThat(secondToken).isNotEqualTo(firstToken);
        assertThat(isRevoked(firstToken)).isFalse();
        assertThat(isRevoked(secondToken)).isFalse();
    }

    @Test
    void login_with_a_wrong_password_should_return_401_and_set_no_cookie() throws Exception {
        register("e2e-badpw@example.com");

        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body("e2e-badpw@example.com", "wrong-password")))
            .andExpect(status().isUnauthorized())
            .andReturn();

        assertThat(result.getResponse().getHeaders("Set-Cookie"))
            .noneMatch(header -> header.startsWith(COOKIE + "="));
    }

    @Test
    void login_with_an_unknown_email_should_return_401() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body("e2e-nobody-here@example.com", PASSWORD)))
            .andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @ValueSource(strings = {"   ", ""})
    void login_with_a_blank_email_should_return_400(String email) throws Exception {
        mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(email, PASSWORD)))
            .andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @ValueSource(strings = {"   ", ""})
    void login_with_a_blank_password_should_return_400(String password) throws Exception {
        mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body("e2e-blank-pw@example.com", password)))
            .andExpect(status().isBadRequest());
    }

    @Test
    void login_with_missing_fields_should_return_400() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().isBadRequest());
    }

    @Test
    void login_with_malformed_json_should_return_400() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{ \"email\": "))
            .andExpect(status().isBadRequest());
    }

    @Test
    void login_with_a_get_request_should_return_405() throws Exception {
        mockMvc.perform(get("/api/v1/auth/login"))
            .andExpect(status().isMethodNotAllowed());
    }

    // PROTECTED ROUTES

    @Test
    void a_protected_endpoint_without_a_token_should_return_401() throws Exception {
        mockMvc.perform(post(PROTECTED_ENDPOINT))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void a_protected_endpoint_with_a_non_bearer_header_should_return_401() throws Exception {
        mockMvc.perform(post(PROTECTED_ENDPOINT)
                .header("Authorization", "Basic dXNlcjpwYXNz"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void a_protected_endpoint_with_a_malformed_bearer_token_should_return_401() throws Exception {
        mockMvc.perform(post(PROTECTED_ENDPOINT)
                .header("Authorization", "Bearer malformed-token"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void a_protected_endpoint_with_an_empty_bearer_token_should_return_401() throws Exception {
        mockMvc.perform(post(PROTECTED_ENDPOINT)
                .header("Authorization", "Bearer "))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void a_protected_endpoint_with_a_refresh_token_as_bearer_should_return_401() throws Exception {
        MvcResult session = login("e2e-refresh-as-bearer@example.com");

        mockMvc.perform(post(PROTECTED_ENDPOINT)
                .header("Authorization", "Bearer " + refreshTokenFrom(session))
                .cookie(refreshCookie(refreshTokenFrom(session))))
            .andExpect(status().isUnauthorized());

        assertThat(isRevoked(refreshTokenFrom(session))).isFalse();
    }

    @Test
    void a_protected_endpoint_with_a_valid_token_should_pass_authentication() throws Exception {
        MvcResult session = login("e2e-protected@example.com");

        mockMvc.perform(post(PROTECTED_ENDPOINT)
                .header("Authorization", authHeaderFor(session))
                .cookie(refreshCookie(refreshTokenFrom(session))))
            .andExpect(status().isOk());
    }

    @Test
    void a_protected_endpoint_with_a_token_of_a_deleted_user_should_return_401() throws Exception {
        MvcResult session = login("e2e-deleted-bearer@example.com");
        String rawRefreshToken = refreshTokenFrom(session);

        // The refresh_tokens foreign key has no cascade, so a user can only be deleted once their tokens are.
        jdbcTemplate.update("DELETE FROM refresh_tokens WHERE user_id = ?", userIdFrom(session));
        jdbcTemplate.update("DELETE FROM users WHERE id = ?", userIdFrom(session));

        mockMvc.perform(post(PROTECTED_ENDPOINT)
                .header("Authorization", authHeaderFor(session))
                .cookie(refreshCookie(rawRefreshToken)))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void the_auth_endpoints_should_stay_public() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body("e2e-public@example.com", PASSWORD)))
            .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body("e2e-public@example.com", PASSWORD)))
            .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/auth/refresh-token"))
            .andExpect(status().isUnauthorized());
    }

    // CURRENT USER

    @Test
    void me_with_a_valid_token_should_return_the_current_user() throws Exception {
        MvcResult session = login("e2e-me@example.com");

        mockMvc.perform(get(ME_ENDPOINT).header("Authorization", authHeaderFor(session)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.id").value(userIdFrom(session).toString()))
            .andExpect(jsonPath("$.data.email").value("e2e-me@example.com"))
            .andExpect(jsonPath("$.data.role").value("USER"))
            .andExpect(jsonPath("$.data.createdAt").isNotEmpty());
    }

    @Test
    void me_should_return_the_caller_and_not_another_user() throws Exception {
        MvcResult sessionA = login("e2e-me-a@example.com");
        MvcResult sessionB = login("e2e-me-b@example.com");

        mockMvc.perform(get(ME_ENDPOINT).header("Authorization", authHeaderFor(sessionA)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").value(userIdFrom(sessionA).toString()));

        mockMvc.perform(get(ME_ENDPOINT).header("Authorization", authHeaderFor(sessionB)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").value(userIdFrom(sessionB).toString()));
    }

    @Test
    void me_should_not_leak_the_password_or_its_hash() throws Exception {
        MvcResult session = login("e2e-me-leak@example.com");

        String responseBody = mockMvc.perform(get(ME_ENDPOINT).header("Authorization", authHeaderFor(session)))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();

        assertThat(responseBody)
            .doesNotContain(PASSWORD)
            .doesNotContain("passwordHash")
            .doesNotContain("password_hash");
    }

    @Test
    void me_with_an_access_token_from_a_refresh_should_return_the_user() throws Exception {
        MvcResult session = login("e2e-me-after-refresh@example.com");
        MvcResult refreshed = refreshOk(refreshTokenFrom(session));

        mockMvc.perform(get(ME_ENDPOINT).header("Authorization", authHeaderFor(refreshed)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").value(userIdFrom(session).toString()));
    }

    @Test
    void me_should_return_the_role_stored_in_the_database() throws Exception {
        MvcResult session = login("e2e-me-promoted@example.com");
        jdbcTemplate.update("UPDATE users SET role = 'ADMIN' WHERE id = ?", userIdFrom(session));

        mockMvc.perform(get(ME_ENDPOINT).header("Authorization", authHeaderFor(session)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.role").value("ADMIN"));
    }

    @Test
    void me_without_a_token_should_return_401() throws Exception {
        mockMvc.perform(get(ME_ENDPOINT)).andExpect(status().isUnauthorized());
    }

    @Test
    void me_with_a_malformed_bearer_token_should_return_401() throws Exception {
        mockMvc.perform(get(ME_ENDPOINT).header("Authorization", "Bearer not-a-jwt"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void me_with_a_refresh_token_as_bearer_should_return_401() throws Exception {
        MvcResult session = login("e2e-me-refresh-as-bearer@example.com");

        mockMvc.perform(get(ME_ENDPOINT).header("Authorization", "Bearer " + refreshTokenFrom(session)))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void me_with_only_the_refresh_cookie_should_return_401() throws Exception {
        MvcResult session = login("e2e-me-cookie-only@example.com");

        mockMvc.perform(get(ME_ENDPOINT).cookie(refreshCookie(refreshTokenFrom(session))))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void me_with_a_token_of_a_deleted_user_should_return_401() throws Exception {
        MvcResult session = login("e2e-me-deleted@example.com");

        // The refresh_tokens foreign key has no cascade, so a user can only be deleted once their tokens are.
        jdbcTemplate.update("DELETE FROM refresh_tokens WHERE user_id = ?", userIdFrom(session));
        jdbcTemplate.update("DELETE FROM users WHERE id = ?", userIdFrom(session));

        mockMvc.perform(get(ME_ENDPOINT).header("Authorization", authHeaderFor(session)))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void me_with_a_post_request_should_return_405() throws Exception {
        MvcResult session = login("e2e-me-post@example.com");

        mockMvc.perform(post(ME_ENDPOINT).header("Authorization", authHeaderFor(session)))
            .andExpect(status().isMethodNotAllowed());
    }

    // REFRESH TOKEN

    @Test
    void refresh_with_a_valid_cookie_should_return_a_new_access_token_and_rotate_the_cookie()
        throws Exception {
        MvcResult session = login("e2e-refresh@example.com");
        String oldRefreshToken = refreshTokenFrom(session);
        String oldAccessToken = accessTokenFrom(session);

        MvcResult result = mockMvc.perform(post("/api/v1/auth/refresh-token")
                .cookie(refreshCookie(oldRefreshToken)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
            .andReturn();

        String newAccessToken = accessTokenFrom(result);
        String newRefreshToken = refreshTokenFrom(result);

        assertThat(newRefreshToken).isNotEqualTo(oldRefreshToken);
        assertThat(jwtService.verifyAccessToken(newAccessToken).email())
            .isEqualTo("e2e-refresh@example.com");
        assertThat(newAccessToken).isNotEqualTo(oldAccessToken);

        assertThat(isRevoked(oldRefreshToken)).isTrue();
        assertThat(isRevoked(newRefreshToken)).isFalse();
    }

    @Test
    void refresh_should_set_the_new_cookie_with_the_same_hardened_attributes() throws Exception {
        MvcResult session = login("e2e-refresh-cookie@example.com");

        MvcResult result = mockMvc.perform(post("/api/v1/auth/refresh-token")
                .cookie(refreshCookie(refreshTokenFrom(session))))
            .andExpect(status().isOk())
            .andExpect(cookie().maxAge(COOKIE, REFRESH_COOKIE_MAX_AGE_SECONDS))
            .andReturn();

        assertThat(setCookieHeader(result))
            .contains("HttpOnly")
            .contains("Secure")
            .contains("Path=" + COOKIE_PATH)
            .contains("SameSite=Strict");
    }

    @Test
    void refresh_response_should_not_contain_the_refresh_token() throws Exception {
        MvcResult session = login("e2e-refresh-body@example.com");

        MvcResult result = refreshOk(refreshTokenFrom(session));

        assertThat(result.getResponse().getContentAsString())
            .doesNotContain(refreshTokenFrom(result));
    }

    @Test
    void refresh_response_should_not_be_cacheable() throws Exception {
        MvcResult session = login("e2e-refresh-nostore@example.com");

        MvcResult result = refreshOk(refreshTokenFrom(session));

        assertThat(result.getResponse().getHeader("Cache-Control")).contains("no-store");
    }

    @Test
    void refresh_should_work_repeatedly_down_a_rotation_chain() throws Exception {
        MvcResult session = login("e2e-chain@example.com");

        MvcResult first = refreshOk(refreshTokenFrom(session));
        MvcResult second = refreshOk(refreshTokenFrom(first));
        MvcResult third = refreshOk(refreshTokenFrom(second));

        assertThat(isRevoked(refreshTokenFrom(first))).isTrue();
        assertThat(isRevoked(refreshTokenFrom(second))).isTrue();
        assertThat(isRevoked(refreshTokenFrom(third))).isFalse();
    }

    @Test
    void refresh_with_a_token_past_its_expiry_should_return_401() throws Exception {
        MvcResult session = login("e2e-expired@example.com");
        String rawRefreshToken = refreshTokenFrom(session);

        expireStoredToken(rawRefreshToken);

        mockMvc.perform(post("/api/v1/auth/refresh-token")
                .cookie(refreshCookie(rawRefreshToken)))
            .andExpect(status().isUnauthorized());

        assertThat(isRevoked(rawRefreshToken)).isFalse();
    }

    @Test
    void refresh_with_a_valid_token_should_still_work_after_an_expired_one_was_rejected()
        throws Exception {
        MvcResult firstSession = login("e2e-mixed@example.com");
        String expiredToken = refreshTokenFrom(firstSession);

        MvcResult secondSession = loginAgain("e2e-mixed@example.com");
        String validToken = refreshTokenFrom(secondSession);

        expireStoredToken(expiredToken);

        mockMvc.perform(post("/api/v1/auth/refresh-token")
                .cookie(refreshCookie(expiredToken)))
            .andExpect(status().isUnauthorized());

        MvcResult result = refreshOk(validToken);

        assertThat(jwtService.verifyAccessToken(accessTokenFrom(result)).email())
            .isEqualTo("e2e-mixed@example.com");
    }

    @Test
    void refresh_without_a_cookie_should_return_401() throws Exception {
        mockMvc.perform(post("/api/v1/auth/refresh-token"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void refresh_with_a_blank_cookie_value_should_return_401() throws Exception {
        mockMvc.perform(post("/api/v1/auth/refresh-token")
                .cookie(refreshCookie("   ")))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void refresh_with_a_malformed_cookie_value_should_return_401() throws Exception {
        mockMvc.perform(post("/api/v1/auth/refresh-token")
                .cookie(refreshCookie("not-a-jwt")))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void refresh_with_an_access_token_in_the_cookie_should_return_401() throws Exception {
        MvcResult session = login("e2e-access-as-refresh@example.com");

        mockMvc.perform(post("/api/v1/auth/refresh-token")
                .cookie(refreshCookie(accessTokenFrom(session))))
            .andExpect(status().isUnauthorized());

        assertThat(isRevoked(refreshTokenFrom(session))).isFalse();
    }

    @Test
    void refresh_for_a_deleted_user_should_return_401_and_issue_no_new_session() throws Exception {
        MvcResult session = login("e2e-refresh-deleted@example.com");
        String rawRefreshToken = refreshTokenFrom(session);
        UUID userId = userIdFrom(session);

        // The refresh_tokens foreign key has no cascade, so a user can only be deleted once their tokens are.
        jdbcTemplate.update("DELETE FROM refresh_tokens WHERE user_id = ?", userId);
        jdbcTemplate.update("DELETE FROM users WHERE id = ?", userId);

        mockMvc.perform(post("/api/v1/auth/refresh-token")
                .cookie(refreshCookie(rawRefreshToken)))
            .andExpect(status().isUnauthorized());

        assertThat(jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM refresh_tokens WHERE user_id = ?", Long.class, userId
        )).isZero();
    }

    @Test
    void refresh_with_a_token_rotated_before_the_grace_period_should_return_401_and_kill_the_session()
        throws Exception {
        MvcResult session = login("e2e-replay@example.com");
        String originalToken = refreshTokenFrom(session);

        MvcResult rotated = refreshOk(originalToken);
        String liveToken = refreshTokenFrom(rotated);
        moveRotationPastGracePeriod(originalToken);

        mockMvc.perform(post("/api/v1/auth/refresh-token")
                .cookie(refreshCookie(originalToken)))
            .andExpect(status().isUnauthorized());

        assertThat(isRevoked(liveToken)).isTrue();
    }

    @Test
    void refresh_with_a_reused_token_should_not_touch_another_users_session() throws Exception {
        MvcResult victim = login("e2e-reuse-victim@example.com");
        MvcResult bystander = login("e2e-reuse-bystander@example.com");
        String victimToken = refreshTokenFrom(victim);

        refreshOk(victimToken);
        moveRotationPastGracePeriod(victimToken);

        mockMvc.perform(post("/api/v1/auth/refresh-token")
                .cookie(refreshCookie(victimToken)))
            .andExpect(status().isUnauthorized());

        assertThat(isRevoked(refreshTokenFrom(bystander))).isFalse();
    }

    @Test
    void refresh_with_a_just_rotated_token_should_return_a_new_cookie_within_the_grace_period() throws Exception {
        MvcResult session = login("e2e-grace@example.com");
        String originalToken = refreshTokenFrom(session);
        String liveToken = refreshTokenFrom(refreshOk(originalToken));

        String reissuedToken = refreshTokenFrom(refreshOk(originalToken));

        assertThat(reissuedToken).isNotEqualTo(liveToken);
        assertThat(isRevoked(reissuedToken)).isFalse();
        assertThat(isRevoked(liveToken)).isFalse();
    }

    // LOGOUT

    @Test
    void logout_should_require_a_valid_bearer_access_token() throws Exception {
        MvcResult session = login("e2e-logout-auth@example.com");
        String rawRefreshToken = refreshTokenFrom(session);

        mockMvc.perform(post("/api/v1/auth/logout")
                .cookie(refreshCookie(rawRefreshToken)))
            .andExpect(status().isUnauthorized());

        assertThat(isRevoked(rawRefreshToken)).isFalse();
    }

    @Test
    void logout_should_revoke_the_token_and_clear_the_cookie() throws Exception {
        MvcResult session = login("e2e-logout@example.com");
        String rawRefreshToken = refreshTokenFrom(session);

        MvcResult result = mockMvc.perform(post("/api/v1/auth/logout")
                .header("Authorization", authHeaderFor(session))
                .cookie(refreshCookie(rawRefreshToken)))
            .andExpect(status().isOk())
            .andExpect(cookie().maxAge(COOKIE, 0))
            .andReturn();

        assertThat(setCookieHeader(result))
            .contains("Path=" + COOKIE_PATH)
            .contains("HttpOnly")
            .contains("Secure")
            .contains("SameSite=Strict");
        assertThat(isRevoked(rawRefreshToken)).isTrue();
    }

    @Test
    void logout_should_leave_the_users_other_sessions_active() throws Exception {
        MvcResult first = login("e2e-logout-multi@example.com");
        MvcResult second = loginAgain("e2e-logout-multi@example.com");

        mockMvc.perform(post("/api/v1/auth/logout")
                .header("Authorization", authHeaderFor(first))
                .cookie(refreshCookie(refreshTokenFrom(first))))
            .andExpect(status().isOk());

        assertThat(isRevoked(refreshTokenFrom(first))).isTrue();
        assertThat(isRevoked(refreshTokenFrom(second))).isFalse();
    }

    @Test
    void logout_should_not_revoke_another_users_tokens() throws Exception {
        MvcResult alice = login("e2e-logout-alice@example.com");
        MvcResult bob = login("e2e-logout-bob@example.com");

        mockMvc.perform(post("/api/v1/auth/logout")
                .header("Authorization", authHeaderFor(alice))
                .cookie(refreshCookie(refreshTokenFrom(alice))))
            .andExpect(status().isOk());

        assertThat(isRevoked(refreshTokenFrom(bob))).isFalse();
    }

    @Test
    void logout_with_another_users_refresh_cookie_should_return_401_and_revoke_nothing()
        throws Exception {
        MvcResult alice = login("e2e-cross-alice@example.com");
        MvcResult bob = login("e2e-cross-bob@example.com");
        String bobToken = refreshTokenFrom(bob);

        mockMvc.perform(post("/api/v1/auth/logout")
                .header("Authorization", authHeaderFor(alice))
                .cookie(refreshCookie(bobToken)))
            .andExpect(status().isUnauthorized());

        assertThat(isRevoked(bobToken)).isFalse();
    }

    @Test
    void logout_without_a_refresh_cookie_but_with_a_valid_access_token_should_return_401()
        throws Exception {
        MvcResult session = login("e2e-logout-missing-cookie@example.com");

        mockMvc.perform(post("/api/v1/auth/logout")
                .header("Authorization", authHeaderFor(session)))
            .andExpect(status().isUnauthorized());

        assertThat(isRevoked(refreshTokenFrom(session))).isFalse();
    }

    @Test
    void logout_with_an_unknown_refresh_cookie_should_return_200_and_clear_the_cookie()
        throws Exception {
        MvcResult session = login("e2e-logout-unknown@example.com");

        mockMvc.perform(post("/api/v1/auth/logout")
                .header("Authorization", authHeaderFor(session))
                .cookie(refreshCookie("a-token-that-was-never-issued")))
            .andExpect(status().isOk())
            .andExpect(cookie().maxAge(COOKIE, 0));

        assertThat(isRevoked(refreshTokenFrom(session))).isFalse();
    }

    @Test
    void logout_twice_should_still_succeed_when_access_is_valid() throws Exception {
        MvcResult session = login("e2e-double-logout@example.com");
        String rawRefreshToken = refreshTokenFrom(session);

        mockMvc.perform(post("/api/v1/auth/logout")
                .header("Authorization", authHeaderFor(session))
                .cookie(refreshCookie(rawRefreshToken)))
            .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/auth/logout")
                .header("Authorization", authHeaderFor(session))
                .cookie(refreshCookie(rawRefreshToken)))
            .andExpect(status().isOk());
    }

    @Test
    void logging_out_should_prevent_a_subsequent_refresh() throws Exception {
        MvcResult session = login("e2e-logout-refresh@example.com");
        String rawRefreshToken = refreshTokenFrom(session);

        mockMvc.perform(post("/api/v1/auth/logout")
                .header("Authorization", authHeaderFor(session))
                .cookie(refreshCookie(rawRefreshToken)))
            .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/auth/refresh-token")
                .cookie(refreshCookie(rawRefreshToken)))
            .andExpect(status().isUnauthorized());
    }

    // FULL LIFECYCLE

    @Test
    void full_flow_register_login_call_protected_route_refresh_logout() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body("e2e-flow@example.com", PASSWORD)))
            .andExpect(status().isCreated());

        MvcResult session = loginAgain("e2e-flow@example.com");

        MvcResult refreshed = refreshOk(refreshTokenFrom(session));

        mockMvc.perform(post("/api/v1/auth/logout")
                .header("Authorization", authHeaderFor(refreshed))
                .cookie(refreshCookie(refreshTokenFrom(refreshed))))
            .andExpect(status().isOk());

        assertThat(isRevoked(refreshTokenFrom(session))).isTrue();
        assertThat(isRevoked(refreshTokenFrom(refreshed))).isTrue();

        mockMvc.perform(post("/api/v1/auth/refresh-token")
                .cookie(refreshCookie(refreshTokenFrom(refreshed))))
            .andExpect(status().isUnauthorized());
    }
}