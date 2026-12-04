package com.ema.apigateway.auth.services;

import com.ema.apigateway.auth.domain.AccessTokenPayload;
import com.ema.apigateway.auth.domain.GeneratedToken;
import com.ema.apigateway.auth.domain.JwtKeys;
import com.ema.apigateway.auth.domain.UserRole;
import com.ema.apigateway.config.settings.AuthSettings;
import com.ema.apigateway.exceptions.UnauthorizedException;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import javax.crypto.SecretKey;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.UUID;

@Service
@Validated
@RequiredArgsConstructor
public class JwtService {
    private final AuthSettings authSettings;
    private final JwtKeys jwtKeys;

    public String generateAccessToken(@NotNull AccessTokenPayload payload) {
        Instant now = Instant.now();

        return Jwts.builder()
            .id(UUID.randomUUID().toString())
            .subject(payload.userId().toString())
            .claim("email", payload.email())
            .claim("role", payload.userRole().name())
            .issuedAt(Date.from(now))
            .expiration(Date.from(now.plus(authSettings.accessTokenExpiryMins(), ChronoUnit.MINUTES)))
            .signWith(jwtKeys.accessTokenKey())
            .compact();
    }

    public AccessTokenPayload verifyAccessToken(String accessToken) {
        if(accessToken == null || accessToken.trim().isEmpty()) {
            throw new UnauthorizedException(
                "Access token is required",
                "INVALID_ACCESS_TOKEN"
            );
        }

        Claims claims = extractClaims(accessToken, jwtKeys.accessTokenKey());

        String subject = claims.getSubject();
        String role = claims.get("role", String.class);

        if (subject == null || role == null) {
            throw new UnauthorizedException(
                "Access token contains invalid claims",
                "INVALID_ACCESS_TOKEN"
            );
        }

        try {
            return new AccessTokenPayload(
                UUID.fromString(subject),
                UserRole.valueOf(role),
                claims.get("email", String.class)
            );
        } catch (IllegalArgumentException exc) {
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
            .signWith(jwtKeys.refreshTokenKey())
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

        Claims claims = extractClaims(refreshToken, jwtKeys.refreshTokenKey());

        String subject = claims.getSubject();

        if (subject == null) {
            throw new UnauthorizedException(
                "Refresh token contains invalid claims",
                "INVALID_REFRESH_TOKEN"
            );
        }

        try {
            return UUID.fromString(subject);
        } catch (IllegalArgumentException exc) {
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
