package com.ema.apigateway.auth.services;

import com.ema.apigateway.auth.domain.JwtPayload;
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

    public String generateAccessToken(JwtPayload payload) {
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

    public String generateRefreshToken(UUID userId) {
        Instant now = Instant.now();

        return Jwts.builder()
            .subject(userId.toString())
            .issuedAt(Date.from(now))
            .expiration(Date.from(now.plus(authSettings.refreshTokenExpiryDays(), ChronoUnit.DAYS)))
            .signWith(refreshTokenKey)
            .compact();
    }

    public JwtPayload verify(String jwtToken) {
        Claims claims = extractClaims(jwtToken);

        return new JwtPayload(
            UUID.fromString(claims.getSubject()),
            UserRole.valueOf(claims.get("role", String.class)),
            claims.get("email", String.class)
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
