package com.ema.apigateway.unit.auth;

import com.ema.apigateway.auth.domain.AccessTokenPayload;
import com.ema.apigateway.auth.domain.GeneratedToken;
import com.ema.apigateway.auth.domain.UserRole;
import com.ema.apigateway.auth.services.JwtService;
import com.ema.apigateway.config.settings.AuthSettings;
import com.ema.apigateway.exceptions.ApiException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

@SpringBootTest
@ActiveProfiles("test")
class JwtServiceTest {

    @Autowired
    private AuthSettings authSettings;

    @Autowired
    private JwtService jwtService;

    private SecretKey accessKey() {
        return Keys.hmacShaKeyFor(authSettings.accessTokenSecret().getBytes(StandardCharsets.UTF_8));
    }

    private SecretKey refreshKey() {
        return Keys.hmacShaKeyFor(authSettings.refreshTokenSecret().getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void should_generate_and_verify_valid_access_token() {
        UUID userId = UUID.randomUUID();
        AccessTokenPayload payload = new AccessTokenPayload(userId, UserRole.USER, "user@example.com");

        String token = jwtService.generateAccessToken(payload);
        AccessTokenPayload verifiedPayload = jwtService.verifyAccessToken(token);

        assertThat(verifiedPayload).isNotNull();
        assertThat(verifiedPayload.userId()).isEqualTo(userId);
        assertThat(verifiedPayload.userRole()).isEqualTo(UserRole.USER);
        assertThat(verifiedPayload.email()).isEqualTo("user@example.com");
    }

    @Test
    void should_throw_unauthorized_status_when_access_token_is_null() {
        assertThatThrownBy(() -> jwtService.verifyAccessToken(null))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void should_throw_unauthorized_status_when_access_token_is_empty() {
        assertThatThrownBy(() -> jwtService.verifyAccessToken(""))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void should_throw_unauthorized_status_when_access_token_is_whitespace() {
        assertThatThrownBy(() -> jwtService.verifyAccessToken("   "))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void should_throw_unauthorized_status_when_access_token_is_expired() {
        String expiredToken = Jwts.builder()
                .subject(UUID.randomUUID().toString())
                .claim("email", "test@example.com")
                .claim("role", UserRole.USER.name())
                .issuedAt(Date.from(Instant.now().minus(30, ChronoUnit.MINUTES)))
                .expiration(Date.from(Instant.now().minus(15, ChronoUnit.MINUTES)))
                .signWith(accessKey())
                .compact();

        assertThatThrownBy(() -> jwtService.verifyAccessToken(expiredToken))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void should_throw_unauthorized_status_when_access_token_has_invalid_signature() {
        SecretKey wrongKey = Keys.hmacShaKeyFor("wrong_secret_key_01234567890123456789".getBytes(StandardCharsets.UTF_8));
        String tamperedToken = Jwts.builder()
                .subject(UUID.randomUUID().toString())
                .claim("email", "test@example.com")
                .claim("role", UserRole.USER.name())
                .issuedAt(Date.from(Instant.now()))
                .expiration(Date.from(Instant.now().plus(15, ChronoUnit.MINUTES)))
                .signWith(wrongKey)
                .compact();

        assertThatThrownBy(() -> jwtService.verifyAccessToken(tamperedToken))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void should_throw_unauthorized_status_when_access_token_is_malformed() {
        assertThatThrownBy(() -> jwtService.verifyAccessToken("invalid.jwt.structure"))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void should_throw_unauthorized_status_when_access_token_is_unsigned() {
        String unsignedToken = Jwts.builder()
                .subject(UUID.randomUUID().toString())
                .claim("email", "test@example.com")
                .claim("role", UserRole.USER.name())
                .issuedAt(Date.from(Instant.now()))
                .expiration(Date.from(Instant.now().plus(15, ChronoUnit.MINUTES)))
                .compact();

        assertThatThrownBy(() -> jwtService.verifyAccessToken(unsignedToken))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void should_throw_unauthorized_status_when_access_token_is_missing_role_claim() {
        String token = Jwts.builder()
                .subject(UUID.randomUUID().toString())
                .claim("email", "test@example.com")
                .issuedAt(Date.from(Instant.now()))
                .expiration(Date.from(Instant.now().plus(15, ChronoUnit.MINUTES)))
                .signWith(accessKey())
                .compact();

        assertThatThrownBy(() -> jwtService.verifyAccessToken(token))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void should_throw_unauthorized_status_when_access_token_has_unknown_role() {
        String token = Jwts.builder()
                .subject(UUID.randomUUID().toString())
                .claim("email", "test@example.com")
                .claim("role", "NOT_A_ROLE")
                .issuedAt(Date.from(Instant.now()))
                .expiration(Date.from(Instant.now().plus(15, ChronoUnit.MINUTES)))
                .signWith(accessKey())
                .compact();

        assertThatThrownBy(() -> jwtService.verifyAccessToken(token))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void should_throw_unauthorized_status_when_access_token_has_invalid_subject() {
        String token = Jwts.builder()
                .subject("not-a-uuid")
                .claim("email", "test@example.com")
                .claim("role", UserRole.USER.name())
                .issuedAt(Date.from(Instant.now()))
                .expiration(Date.from(Instant.now().plus(15, ChronoUnit.MINUTES)))
                .signWith(accessKey())
                .compact();

        assertThatThrownBy(() -> jwtService.verifyAccessToken(token))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void should_throw_unauthorized_status_when_access_token_is_missing_subject() {
        String token = Jwts.builder()
                .claim("email", "test@example.com")
                .claim("role", UserRole.USER.name())
                .issuedAt(Date.from(Instant.now()))
                .expiration(Date.from(Instant.now().plus(15, ChronoUnit.MINUTES)))
                .signWith(accessKey())
                .compact();

        assertThatThrownBy(() -> jwtService.verifyAccessToken(token))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void should_throw_unauthorized_status_when_refresh_token_used_as_access_token() {
        String refreshToken = jwtService.generateRefreshToken(UUID.randomUUID()).token();

        assertThatThrownBy(() -> jwtService.verifyAccessToken(refreshToken))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void should_generate_and_verify_valid_refresh_token() {
        UUID userId = UUID.randomUUID();

        GeneratedToken generatedToken = jwtService.generateRefreshToken(userId);
        UUID verifiedUserId = jwtService.verifyRefreshToken(generatedToken.token());

        assertThat(generatedToken.token()).isNotNull();
        assertThat(generatedToken.expiresAt()).isNotNull();
        assertThat(verifiedUserId).isEqualTo(userId);
    }

    @Test
    void should_set_refresh_token_expiry_from_settings() {
        GeneratedToken generatedToken = jwtService.generateRefreshToken(UUID.randomUUID());

        Instant expectedExpiry = Instant.now().plus(authSettings.refreshTokenExpiryDays(), ChronoUnit.DAYS);

        assertThat(generatedToken.expiresAt()).isCloseTo(expectedExpiry, within(1L, ChronoUnit.MINUTES));
    }

    @Test
    void should_generate_unique_refresh_tokens_for_same_user() {
        UUID userId = UUID.randomUUID();

        GeneratedToken first = jwtService.generateRefreshToken(userId);
        GeneratedToken second = jwtService.generateRefreshToken(userId);

        assertThat(first.token()).isNotEqualTo(second.token());
    }

    @Test
    void should_throw_unauthorized_status_when_refresh_token_is_null() {
        assertThatThrownBy(() -> jwtService.verifyRefreshToken(null))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void should_throw_unauthorized_status_when_refresh_token_is_empty() {
        assertThatThrownBy(() -> jwtService.verifyRefreshToken(""))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void should_throw_unauthorized_status_when_refresh_token_is_whitespace() {
        assertThatThrownBy(() -> jwtService.verifyRefreshToken("   "))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void should_throw_unauthorized_status_when_refresh_token_is_expired() {
        String expiredRefreshToken = Jwts.builder()
                .subject(UUID.randomUUID().toString())
                .issuedAt(Date.from(Instant.now().minus(10, ChronoUnit.DAYS)))
                .expiration(Date.from(Instant.now().minus(3, ChronoUnit.DAYS)))
                .signWith(refreshKey())
                .compact();

        assertThatThrownBy(() -> jwtService.verifyRefreshToken(expiredRefreshToken))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void should_throw_unauthorized_status_when_refresh_token_has_invalid_signature() {
        SecretKey wrongKey = Keys.hmacShaKeyFor("wrong_secret_key_01234567890123456789".getBytes(StandardCharsets.UTF_8));
        String tamperedToken = Jwts.builder()
                .subject(UUID.randomUUID().toString())
                .issuedAt(Date.from(Instant.now()))
                .expiration(Date.from(Instant.now().plus(7, ChronoUnit.DAYS)))
                .signWith(wrongKey)
                .compact();

        assertThatThrownBy(() -> jwtService.verifyRefreshToken(tamperedToken))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void should_throw_unauthorized_status_when_refresh_token_is_malformed() {
        assertThatThrownBy(() -> jwtService.verifyRefreshToken("invalid.jwt.structure"))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void should_throw_unauthorized_status_when_refresh_token_is_unsigned() {
        String unsignedToken = Jwts.builder()
                .subject(UUID.randomUUID().toString())
                .issuedAt(Date.from(Instant.now()))
                .expiration(Date.from(Instant.now().plus(7, ChronoUnit.DAYS)))
                .compact();

        assertThatThrownBy(() -> jwtService.verifyRefreshToken(unsignedToken))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void should_throw_unauthorized_status_when_refresh_token_has_invalid_subject() {
        String token = Jwts.builder()
                .subject("not-a-uuid")
                .issuedAt(Date.from(Instant.now()))
                .expiration(Date.from(Instant.now().plus(7, ChronoUnit.DAYS)))
                .signWith(refreshKey())
                .compact();

        assertThatThrownBy(() -> jwtService.verifyRefreshToken(token))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void should_throw_unauthorized_status_when_refresh_token_is_missing_subject() {
        String token = Jwts.builder()
                .issuedAt(Date.from(Instant.now()))
                .expiration(Date.from(Instant.now().plus(7, ChronoUnit.DAYS)))
                .signWith(refreshKey())
                .compact();

        assertThatThrownBy(() -> jwtService.verifyRefreshToken(token))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void should_throw_unauthorized_status_when_access_token_used_as_refresh_token() {
        UUID userId = UUID.randomUUID();
        AccessTokenPayload payload = new AccessTokenPayload(userId, UserRole.ADMIN, "admin@example.com");

        String accessToken = jwtService.generateAccessToken(payload);

        assertThatThrownBy(() -> jwtService.verifyRefreshToken(accessToken))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }
}