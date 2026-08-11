package com.ema.apigateway.auth.services;

import com.ema.apigateway.auth.domain.AccessTokenPayload;
import com.ema.apigateway.auth.domain.GeneratedRefreshToken;
import com.ema.apigateway.auth.domain.RefreshTokenPayload;
import com.ema.apigateway.auth.domain.UserRole;
import com.ema.apigateway.config.AuthSettings;
import com.ema.apigateway.exceptions.UnprocessableEntityException;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.Map;
import java.util.UUID;

@Service
public class JwtService {
    private final AuthSettings authSettings;
    private final SecretKey accessTokenKey;
    private final SecretKey refreshTokenKey;

    public JwtService(AuthSettings authSettings) {
        this.authSettings = authSettings;
        this.accessTokenKey = Keys.hmacShaKeyFor(authSettings.accessTokenSecret().getBytes(StandardCharsets.UTF_8));
        this.refreshTokenKey = Keys.hmacShaKeyFor(authSettings.refreshTokenSecret().getBytes(StandardCharsets.UTF_8));
    }

    public String generateAccessToken(AccessTokenPayload payload) {
        Instant now = Instant.now();

        return Jwts.builder()
            .subject(payload.userId().toString())
            .claim("email", payload.email())
            .claim("role", payload.userRole().name())
            .issuedAt(Date.from(now))
            .expiration(Date.from(now.plus(authSettings.accessTokenExpiryMins(), ChronoUnit.MINUTES)))
            .signWith(accessTokenKey)
            .compact();
    }

    public AccessTokenPayload verifyAccessToken(String accessToken) {
        Claims claims = extractClaims(accessToken);

        return new AccessTokenPayload(
            UUID.fromString(claims.getSubject()),
            UserRole.valueOf(claims.get("role", String.class)),
            claims.get("email", String.class)
        );
    }

    public GeneratedRefreshToken generateRefreshToken(UUID userId) {
        Instant now = Instant.now();
        Instant expiresAt = now.plus(authSettings.refreshTokenExpiryDays(), ChronoUnit.DAYS);

        String refreshToken = Jwts.builder()
            .subject(userId.toString())
            .claim("expires_at", expiresAt)
            .issuedAt(Date.from(now))
            .expiration(Date.from(expiresAt))
            .signWith(refreshTokenKey)
            .compact();

        return new GeneratedRefreshToken(refreshToken, expiresAt);
    }

    public RefreshTokenPayload verifyRefreshToken(String refreshToken) {
        Claims claims = extractClaims(refreshToken);

        return new RefreshTokenPayload(
            UUID.fromString(claims.getSubject()),
            claims.get("expires_at", Instant.class)
        );
    }

    private Claims extractClaims(String jwtToken) {
        try {
            return Jwts.parser()
                .verifyWith(accessTokenKey)
                .build()
                .parseSignedClaims(jwtToken)
                .getPayload();
        } catch (JwtException | IllegalArgumentException exc) {
            throw new UnprocessableEntityException(
                "Error occurred whilst verifying JWT token",
                "JWT_VERIFICATION_FAILED",
                Map.of("cause", exc)
            );
        }
    }
}
