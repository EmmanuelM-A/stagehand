package com.ema.apigateway.e2e;

import com.ema.apigateway.auth.domain.AccessTokenPayload;
import com.ema.apigateway.auth.entities.RefreshToken;
import com.ema.apigateway.auth.repositories.RefreshTokenRepository;
import com.ema.apigateway.auth.services.JwtService;
import com.ema.apigateway.auth.services.TokenService;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;

/**
 * End-to-end tests for AuthController.
 * Requests run through the real servlet stack: Spring Security's filter chain,
 * AuthenticationFilter, the controller, the service, and Postgres-shaped H2.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthControllerTest {

    private static final String PASSWORD = "P@ssword123";
    private static final String COOKIE = "stagehand_refresh_token";
    private static final String COOKIE_PATH = "/api/v1/auth";
    private static final String PROTECTED_ENDPOINT = "/api/v1/auth/logout";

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

    private MvcResult login(String email) throws Exception {
        register(email);
        return mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(email, PASSWORD)))
            .andExpect(status().isOk())
            .andReturn();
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

    private String authHeaderFor(MvcResult result) throws Exception {
        return "Bearer " + accessTokenFrom(result);
    }

    private String malformedBearerHeader() {
        return "Bearer " + "malformed-token";
    }

    private Optional<RefreshToken> storedTokenFor(String rawRefreshToken) {
        return refreshTokenRepository.findByTokenHash(tokenService.hashToken(rawRefreshToken));
    }

    private void expireStoredToken(String rawRefreshToken) {
        jdbcTemplate.update(
            "UPDATE refresh_tokens SET expires_at = ? WHERE token_hash = ?",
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
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").isNotEmpty())
            .andExpect(jsonPath("$.data.email").value("e2e-register@example.com"))
            .andExpect(jsonPath("$.data.role").value("USER"))
            .andExpect(jsonPath("$.data.createdAt").isNotEmpty());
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
    void register_with_a_duplicate_email_should_return_409_with_the_standard_error_shape()
        throws Exception {
        register("e2e-dup@example.com");

        mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body("e2e-dup@example.com", PASSWORD)))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.success").value(false))
            .andExpect(jsonPath("$.error.code").value("USER_ALREADY_EXISTS"));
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
    void login_should_not_return_the_refresh_token_in_the_response_body() throws Exception {
        MvcResult result = login("e2e-nobody@example.com");

        String rawRefreshToken = refreshTokenFrom(result);
        String responseBody = result.getResponse().getContentAsString();

        assertThat(responseBody)
            .doesNotContain(rawRefreshToken)
            .doesNotContain("refreshToken");
    }

    @Test
    void login_with_a_wrong_password_should_return_401_with_the_standard_error_shape()
        throws Exception {
        register("e2e-badpw@example.com");

        mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body("e2e-badpw@example.com", "wrong-password")))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.success").value(false))
            .andExpect(jsonPath("$.error.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    void login_with_an_unknown_email_should_return_401() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body("e2e-nobody-here@example.com", PASSWORD)))
            .andExpect(status().isUnauthorized());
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
    void a_protected_endpoint_with_a_malformed_token_should_return_401() throws Exception {
        mockMvc.perform(post(PROTECTED_ENDPOINT)
                .header("Authorization", "Bearer malformed-token"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void a_protected_endpoint_with_a_bearer_malformed_token_should_return_401() throws Exception {
        mockMvc.perform(post(PROTECTED_ENDPOINT)
                .header("Authorization", "Bearer malformed-token"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void a_protected_endpoint_with_a_malformed_bearer_token_should_return_401() throws Exception {
        mockMvc.perform(post(PROTECTED_ENDPOINT)
                .header("Authorization", malformedBearerHeader()))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void a_protected_endpoint_with_a_valid_token_should_pass_authentication() throws Exception {
        MvcResult session = login("e2e-protected@example.com");

        mockMvc.perform(post(PROTECTED_ENDPOINT)
                .header("Authorization", authHeaderFor(session)))
            .andExpect(status().isOk());
    }

    @Test
    void the_auth_endpoints_should_stay_public() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body("e2e-public@example.com", PASSWORD)))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.success").value(false))
            .andExpect(jsonPath("$.error.code").value("INVALID_CREDENTIALS"));
    }

    // REFRESH TOKEN

    @Test
    void refresh_with_a_valid_cookie_should_return_a_new_access_token_and_rotate_the_cookie()
        throws Exception {
        MvcResult session = login("e2e-refresh@example.com");
        String oldRefreshToken = refreshTokenFrom(session);
        String oldAccessToken = accessTokenFrom(session);

        MvcResult result = mockMvc.perform(post("/api/v1/auth/refresh-token")
                .cookie(new jakarta.servlet.http.Cookie(COOKIE, oldRefreshToken)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
            .andReturn();

        String newAccessToken = accessTokenFrom(result);
        String newRefreshToken = refreshTokenFrom(result);

        assertThat(newRefreshToken).isNotEqualTo(oldRefreshToken);
        assertThat(jwtService.verifyAccessToken(newAccessToken).email())
            .isEqualTo("e2e-refresh@example.com");
        assertThat(newAccessToken).isNotEqualTo(oldAccessToken);

        assertThat(storedTokenFor(oldRefreshToken).orElseThrow().isRevoked()).isTrue();
        assertThat(storedTokenFor(newRefreshToken).orElseThrow().isRevoked()).isFalse();
    }

    @Test
    void refresh_response_should_not_contain_the_refresh_token() throws Exception {
        MvcResult session = login("e2e-refresh-body@example.com");

        MvcResult result = mockMvc.perform(post("/api/v1/auth/refresh-token")
                .cookie(new jakarta.servlet.http.Cookie(COOKIE, refreshTokenFrom(session))))
            .andExpect(status().isOk())
            .andReturn();

        assertThat(result.getResponse().getContentAsString())
            .doesNotContain(refreshTokenFrom(result));
    }

    @Test
    void refresh_with_a_token_past_its_expiry_should_be_rejected() throws Exception {
        MvcResult session = login("e2e-expired@example.com");
        String rawRefreshToken = refreshTokenFrom(session);

        expireStoredToken(rawRefreshToken);

        mockMvc.perform(post("/api/v1/auth/refresh-token")
                .cookie(new jakarta.servlet.http.Cookie(COOKIE, rawRefreshToken)))
            .andExpect(status().isUnauthorized());

        assertThat(storedTokenFor(rawRefreshToken).orElseThrow().isRevoked()).isFalse();
    }

    @Test
    void refresh_with_a_valid_token_should_still_work_after_an_expired_one_was_rejected()
        throws Exception {
        MvcResult firstSession = login("e2e-mixed@example.com");
        String expiredToken = refreshTokenFrom(firstSession);

        MvcResult secondSession = mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body("e2e-mixed@example.com", PASSWORD)))
            .andExpect(status().isOk())
            .andReturn();
        String validToken = refreshTokenFrom(secondSession);

        expireStoredToken(expiredToken);

        mockMvc.perform(post("/api/v1/auth/refresh-token")
                .cookie(new jakarta.servlet.http.Cookie(COOKIE, expiredToken)))
            .andExpect(status().isUnauthorized());

        MvcResult result = mockMvc.perform(post("/api/v1/auth/refresh-token")
                .cookie(new jakarta.servlet.http.Cookie(COOKIE, validToken)))
            .andExpect(status().isOk())
            .andReturn();

        assertThat(jwtService.verifyAccessToken(accessTokenFrom(result)).email())
            .isEqualTo("e2e-mixed@example.com");
    }

    @Test
    void refresh_without_a_cookie_should_return_401() throws Exception {
        mockMvc.perform(post("/api/v1/auth/refresh-token"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.success").value(false))
            .andExpect(jsonPath("$.error.code").value("MISSING_REFRESH_TOKEN"));
    }

    @Test
    void refresh_with_a_malformed_cookie_value_should_be_rejected() throws Exception {
        mockMvc.perform(post("/api/v1/auth/refresh-token")
                .cookie(new jakarta.servlet.http.Cookie(COOKIE, "not-a-jwt")))
            .andExpect(status().is4xxClientError());
    }

    @Test
    void refresh_with_an_already_rotated_token_should_return_401_and_kill_the_session()
        throws Exception {
        MvcResult session = login("e2e-replay@example.com");
        String originalToken = refreshTokenFrom(session);

        MvcResult rotated = mockMvc.perform(post("/api/v1/auth/refresh-token")
                .cookie(new jakarta.servlet.http.Cookie(COOKIE, originalToken)))
            .andExpect(status().isOk())
            .andReturn();
        String liveToken = refreshTokenFrom(rotated);

        mockMvc.perform(post("/api/v1/auth/refresh-token")
                .cookie(new jakarta.servlet.http.Cookie(COOKIE, originalToken)))
            .andExpect(status().isUnauthorized());

        assertThat(storedTokenFor(liveToken).orElseThrow().isRevoked()).isTrue();
    }

    // ////////////////////////////////// LOGOUT ////////////////////////////////////

    @Test
    void logout_should_require_a_valid_bearer_access_token() throws Exception {
        MvcResult session = login("e2e-logout-auth@example.com");
        String rawRefreshToken = refreshTokenFrom(session);

        mockMvc.perform(post("/api/v1/auth/logout")
                .cookie(new jakarta.servlet.http.Cookie(COOKIE, rawRefreshToken)))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void logout_should_revoke_the_token_and_clear_the_cookie() throws Exception {
        MvcResult session = login("e2e-logout@example.com");
        String rawRefreshToken = refreshTokenFrom(session);

        MvcResult result = mockMvc.perform(post("/api/v1/auth/logout")
                .header("Authorization", authHeaderFor(session))
                .cookie(new jakarta.servlet.http.Cookie(COOKIE, rawRefreshToken)))
            .andExpect(status().isOk())
            .andExpect(cookie().maxAge(COOKIE, 0))
            .andReturn();

        assertThat(setCookieHeader(result)).contains("Path=" + COOKIE_PATH);
        assertThat(storedTokenFor(rawRefreshToken).orElseThrow().isRevoked()).isTrue();
    }

    @Test
    void logout_without_a_refresh_cookie_but_with_a_valid_access_token_should_return_401() throws Exception {
        MvcResult session = login("e2e-logout-missing-cookie@example.com");

        mockMvc.perform(post("/api/v1/auth/logout")
                .header("Authorization", authHeaderFor(session)))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.success").value(false))
            .andExpect(jsonPath("$.error.code").value("MISSING_REFRESH_TOKEN"));
    }

    @Test
    void logout_twice_should_still_succeed_when_access_is_valid() throws Exception {
        MvcResult session = login("e2e-double-logout@example.com");
        String rawRefreshToken = refreshTokenFrom(session);

        mockMvc.perform(post("/api/v1/auth/logout")
                .header("Authorization", authHeaderFor(session))
                .cookie(new jakarta.servlet.http.Cookie(COOKIE, rawRefreshToken)))
            .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/auth/logout")
                .header("Authorization", authHeaderFor(session))
                .cookie(new jakarta.servlet.http.Cookie(COOKIE, rawRefreshToken)))
            .andExpect(status().isOk());
    }

    @Test
    void logging_out_should_prevent_a_subsequent_refresh() throws Exception {
        MvcResult session = login("e2e-logout-refresh@example.com");
        String rawRefreshToken = refreshTokenFrom(session);

        mockMvc.perform(post("/api/v1/auth/logout")
                .header("Authorization", authHeaderFor(session))
                .cookie(new jakarta.servlet.http.Cookie(COOKIE, rawRefreshToken)))
            .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/auth/refresh-token")
                .cookie(new jakarta.servlet.http.Cookie(COOKIE, rawRefreshToken)))
            .andExpect(status().isUnauthorized());
    }

    // ////////////////////////////////// FULL LIFECYCLE  ////////////////////////////////////

    @Test
    void full_flow_register_login_call_protected_route_refresh_logout() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body("e2e-flow@example.com", PASSWORD)))
            .andExpect(status().isOk());

        MvcResult session = mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body("e2e-flow@example.com", PASSWORD)))
            .andExpect(status().isOk())
            .andReturn();

        MvcResult refreshed = mockMvc.perform(post("/api/v1/auth/refresh-token")
                .cookie(new jakarta.servlet.http.Cookie(COOKIE, refreshTokenFrom(session))))
            .andExpect(status().isOk())
            .andReturn();

        MvcResult logout = mockMvc.perform(post("/api/v1/auth/logout")
                .header("Authorization", "Bearer " + accessTokenFrom(refreshed))
                .cookie(new jakarta.servlet.http.Cookie(COOKIE, refreshTokenFrom(refreshed))))
            .andExpect(status().isOk())
            .andReturn();

        assertThat(logout.getResponse().getStatus()).isEqualTo(200);
        assertThat(storedTokenFor(refreshTokenFrom(refreshed)).orElseThrow().isRevoked()).isTrue();
    }
}
