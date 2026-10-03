package com.ema.apigateway.auth.services;

import com.ema.apigateway.auth.domain.AccessTokenPayload;
import com.ema.apigateway.auth.domain.GeneratedToken;
import com.ema.apigateway.auth.domain.UserRole;
import com.ema.apigateway.config.settings.AuthSettings;
import com.ema.apigateway.exceptions.UnauthorizedException;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.UUID;

@Service
@Validated
public class JwtService {
    private final AuthSettings authSettings;
    private final SecretKey accessTokenKey;
    private final SecretKey refreshTokenKey;

    public JwtService(AuthSettings authSettings) {
        this.authSettings = authSettings;
        this.accessTokenKey = Keys.hmacShaKeyFor(authSettings.accessTokenSecret().getBytes(StandardCharsets.UTF_8));
        this.refreshTokenKey = Keys.hmacShaKeyFor(authSettings.refreshTokenSecret().getBytes(StandardCharsets.UTF_8));
    }

    public String generateAccessToken(@NotNull AccessTokenPayload payload) {
        Instant now = Instant.now();

        return Jwts.builder()
            .id(UUID.randomUUID().toString())
            .subject(payload.userId().toString())
            .claim("email", payload.email())
            .claim("role", payload.userRole().name())
            .issuedAt(Date.from(now))
            .expiration(Date.from(now.plus(authSettings.accessTokenExpiryMins(), ChronoUnit.MINUTES)))
            .signWith(accessTokenKey)
            .compact();
    }

    public AccessTokenPayload verifyAccessToken(String accessToken) {
        if(accessToken == null || accessToken.trim().isEmpty()) {
            throw new UnauthorizedException(
                "Access token is required",
                "INVALID_ACCESS_TOKEN"
            );
        }

        Claims claims = extractClaims(accessToken, accessTokenKey);

        try {
            return new AccessTokenPayload(
                UUID.fromString(claims.getSubject()),
                UserRole.valueOf(claims.get("role", String.class)),
                claims.get("email", String.class)
            );
        } catch (IllegalArgumentException | NullPointerException exc) {
            throw new UnauthorizedException(
                "Access token contains invalid claims",
                "INVALID_ACCESS_TOKEN",
                exc
            );
        }
    }

    public GeneratedToken generateRefreshToken(@NotNull UUID userId) {
        Instant now = Instant.now();
        Instant expiresAt = now.plus(authSettings.refreshTokenExpiryDays(), ChronoUnit.DAYS);

        String refreshToken = Jwts.builder()
            .id(UUID.randomUUID().toString())
            .subject(userId.toString())
            .issuedAt(Date.from(now))
            .expiration(Date.from(expiresAt))
            .signWith(refreshTokenKey)
            .compact();

        return new GeneratedToken(refreshToken, expiresAt); // DO NOT REMOVE expiresAt!! Needed elsewhere!!
    }


    public UUID verifyRefreshToken(String refreshToken) {
        if(refreshToken == null || refreshToken.isBlank()) {
            throw new UnauthorizedException(
                "Refresh token is required",
                "INVALID_REFRESH_TOKEN"
            );
        }

        Claims claims = extractClaims(refreshToken, refreshTokenKey);

        try {
            return UUID.fromString(claims.getSubject());
        } catch (IllegalArgumentException | NullPointerException exc) {
            throw new UnauthorizedException(
                "Refresh token contains invalid claims",
                "INVALID_REFRESH_TOKEN",
                exc
            );
        }
    }

    private Claims extractClaims(@NotBlank String jwtToken, @NotNull SecretKey key) {
        try {
            return Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(jwtToken)
                .getPayload();
        } catch (JwtException | IllegalArgumentException exc) {
            throw new UnauthorizedException(
                "Error occurred whilst verifying JWT token",
                "INVALID_JWT_TOKEN",
                exc
            );
        }
    }
}
