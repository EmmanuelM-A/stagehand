package com.ema.apigateway.auth.services;

import com.ema.apigateway.auth.domain.*;
import com.ema.apigateway.auth.dto.LoginUser;
import com.ema.apigateway.auth.dto.RegisterUser;
import com.ema.apigateway.auth.dto.ViewableUser;
import com.ema.apigateway.auth.entities.RefreshToken;
import com.ema.apigateway.auth.entities.User;
import com.ema.apigateway.auth.repositories.RefreshTokenRepository;
import com.ema.apigateway.auth.repositories.UserRepository;
import com.ema.apigateway.auth.services.interfaces.PasswordEncoder;
import com.ema.apigateway.config.settings.AuthSettings;
import com.ema.apigateway.exceptions.ConflictException;
import com.ema.apigateway.exceptions.UnauthorizedException;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@Validated
public class AuthService {
    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final JwtService jwtService;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final AuthSettings authSettings;

    /**
     * A dummy password hash used to mitigate timing attacks during login
     * attempts with non-existent users.
     */
    private final String dummyPasswordHash;

    public AuthService(
        UserRepository userRepository,
        RefreshTokenRepository refreshTokenRepository,
        JwtService jwtService,
        PasswordEncoder passwordEncoder,
        TokenService tokenService,
        AuthSettings authSettings
    ) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.jwtService = jwtService;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.authSettings = authSettings;

        this.dummyPasswordHash = passwordEncoder.encode("dummyPassword123!@#");
    }

    @Transactional
    public ViewableUser register(@NotNull @Valid RegisterUser data) {
        String email = normalizeEmail(data.email());

        boolean isEmailTaken = userRepository.findUserByEmail(email).isPresent();

        if(isEmailTaken) {
            throw new ConflictException(
                "Unable to register with the provided credentials",
                "USER_ALREADY_EXISTS"
            );
        }

        log.debug("Registration credentials for the user '{}' have been verified", email);

        String passwordHash = passwordEncoder.encode(data.password());

        User userData = new User(email, passwordHash, UserRole.USER);

        User savedUser = userRepository.saveUser(userData);

        log.debug("Registration successful for the user '{}'", savedUser.getEmail());

        return ViewableUser.toViewable(savedUser);
    }

    @Transactional
    public ResultOfLogin login(@NotNull @Valid LoginUser data) {
        Optional<User> userFound = userRepository.findUserByEmail(
            normalizeEmail(data.email())
        );

        String passwordHashToCheck = userFound.map(User::getPasswordHash).orElse(dummyPasswordHash);

        boolean matches = passwordEncoder.matches(data.password(), passwordHashToCheck);

        if(userFound.isEmpty() || !matches) {
            throw new UnauthorizedException(
                "The email or password provided is incorrect",
                "INVALID_CREDENTIALS"
            );
        }

        User dbUser = userFound.get();

        log.debug("Login credentials verified for the user '{}'", dbUser.getEmail());

        RefreshedTokens tokens = generateNewTokens(dbUser);

        log.debug("Login successful for the user '{}'", dbUser.getEmail());

        return new ResultOfLogin(
            ViewableUser.toViewable(dbUser),
            tokens.accessToken(),
            tokens.refreshToken()
        );
    }

    @Transactional
    public void logout(@NotNull UUID userId, String refreshToken) {
        if(refreshToken == null || refreshToken.isBlank()) {
            log.warn("Logout called with empty refresh token");
            return;
        }

        String tokenHash = tokenService.hashToken(refreshToken);

        Optional<RefreshToken> tokenFound = refreshTokenRepository.findByTokenHash(tokenHash);

        if(tokenFound.isEmpty()) {
            log.warn("Logout called with unknown refresh token; treating as already logged out");
            return;
        }

        RefreshToken storedToken = tokenFound.get();

        userRepository.findUserById(userId)
            .orElseThrow(() -> new UnauthorizedException(
                "The user is not authorized to perform this action",
                "USER_NOT_FOUND"
            ));

        if(!storedToken.getUserId().equals(userId)) {
            log.warn(
                "The user '{}' attempted to log out with a refresh token owned by the user '{}'",
                userId,
                storedToken.getUserId()
            );
            throw new UnauthorizedException("Refresh token is invalid", "INVALID_REFRESH_TOKEN");
        }

        log.debug("Found refresh token for the user '{}'", storedToken.getUserId());

        if(storedToken.isRevoked()) {
            log.warn("Logout called with already-revoked token for the user '{}'", storedToken.getUserId());
            return;
        }

        boolean revoked = refreshTokenRepository.revokeToken(storedToken.getId());

        if(!revoked) {
            log.debug("Logout called but token revocation failed for the user '{}'", storedToken.getUserId());
            return;
        }

        log.info("The user '{}' has logged out", storedToken.getUserId());
    }

    /**
     * Rotates the refresh token. Reusing a revoked token revokes every token the user has, unless refresh rotated it
     * within the reuse grace period: then it gets a fresh pair, so a browser that missed the rotated cookie (e.g. a
     * page load cut off mid-refresh) stays logged in.
     */
    @Transactional
    public RefreshedTokens refreshAccessToken(String rawRefreshToken) {
        if(rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new UnauthorizedException("Refresh token is required", "INVALID_REFRESH_TOKEN");
        }

        UUID userId = jwtService.verifyRefreshToken(rawRefreshToken);

        String refreshTokenHash = tokenService.hashToken(rawRefreshToken);

        RefreshToken storedToken = refreshTokenRepository.findByTokenHash(refreshTokenHash)
            .orElseThrow(() -> new UnauthorizedException(
                "Refresh token could not be found",
                "INVALID_REFRESH_TOKEN"
            ));

        if(!storedToken.getUserId().equals(userId)) {
            log.warn("Refresh token subject does not match the stored owner for the user '{}'", userId);
            throw new UnauthorizedException("Refresh token is invalid", "INVALID_REFRESH_TOKEN");
        }

        Instant now = Instant.now();

        if(storedToken.isRevoked() && !wasRotatedWithinGrace(storedToken, now)) {
            log.warn("Revoked refresh token reused, revoking all tokens for the user '{}'", userId);
            refreshTokenRepository.revokeAllTokensForUser(userId); // Runs in its own transaction
            throw new UnauthorizedException("Refresh token is invalid", "INVALID_REFRESH_TOKEN");
        }

        if(storedToken.getExpiresAt().isBefore(now)) {
            throw new UnauthorizedException("Refresh token is invalid", "INVALID_REFRESH_TOKEN");
        }

        User dbUser = userRepository.findUserById(userId)
            .orElseThrow(() -> new UnauthorizedException(
                "User with the provided token cannot be found",
                "INVALID_REFRESH_TOKEN"
            ));

        if(storedToken.isRevoked()) {
            log.info("Refresh token reused within the grace period for the user '{}'", userId);
        } else if(!refreshTokenRepository.rotateToken(storedToken.getId(), now)) {
            if(!wasRotatedWithinGrace(storedToken, now)) {
                log.warn("Concurrent refresh token use detected, revoking all tokens for the user '{}'", userId);
                refreshTokenRepository.revokeAllTokensForUser(userId); // Runs in its own transaction
                throw new UnauthorizedException("Refresh token is invalid", "INVALID_REFRESH_TOKEN");
            }

            log.info("Concurrent refresh token use within the grace period for the user '{}'", userId);
        }

        RefreshedTokens refreshedTokens = generateNewTokens(dbUser);

        log.debug("New access and refresh tokens issued for the user '{}'", userId);

        return refreshedTokens;
    }

    private boolean wasRotatedWithinGrace(RefreshToken token, Instant now) {
        Instant graceStart = now.minusSeconds(authSettings.refreshTokenReuseGraceSecs());

        return refreshTokenRepository.wasRotatedSince(token.getId(), graceStart);
    }

    public ViewableUser getCurrentUser(@NotNull UUID userId) {
        User user = userRepository.findUserById(userId)
            .orElseThrow(() -> new UnauthorizedException(
                "The user is not authorized to perform this action",
                "USER_NOT_FOUND"
            ));

        return ViewableUser.toViewable(user);
    }

    /**
     * Helper method to create access and refresh tokens as well as persist the refresh token to the database.
     *
     * @param dbUser The user for whom to generate tokens for.
     *
     * @return A RefreshedTokens object containing the new access and refresh tokens.
     */
    private RefreshedTokens generateNewTokens(User dbUser) {
        String accessToken = jwtService.generateAccessToken(
            new AccessTokenPayload(
                dbUser.getId(),
                dbUser.getRole(),
                dbUser.getEmail()
            )
        );

        log.debug("Access token generated for the user '{}'", dbUser.getEmail());

        GeneratedToken generatedRefreshToken = jwtService.generateRefreshToken(dbUser.getId());

        String hashedRefreshToken = tokenService.hashToken(generatedRefreshToken.token());

        refreshTokenRepository.saveRefreshToken(
            new RefreshToken(
                dbUser.getId(),
                hashedRefreshToken,
                generatedRefreshToken.expiresAt()
            )
        );

        log.debug("Refresh token generated and persisted for the user '{}'", dbUser.getEmail());

        return new RefreshedTokens(accessToken, generatedRefreshToken.token());
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
