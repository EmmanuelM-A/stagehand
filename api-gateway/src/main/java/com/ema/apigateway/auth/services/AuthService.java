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
import com.ema.apigateway.exceptions.ConflictException;
import com.ema.apigateway.exceptions.UnauthorizedException;
import jakarta.transaction.Transactional;
import jakarta.validation.constraints.NotNull;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.time.Instant;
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

    public AuthService(
        UserRepository userRepository,
        RefreshTokenRepository refreshTokenRepository,
        JwtService jwtService,
        PasswordEncoder passwordEncoder,
        TokenService tokenService
    ) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.jwtService = jwtService;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
    }

    public ViewableUser register(@NotNull RegisterUser data) {
        boolean isEmailTaken = userRepository.findUserByEmail(data.email()).isPresent();

        if(isEmailTaken) {
            throw new ConflictException(
                "Unable to register with the provided credentials",
                "USER_ALREADY_EXISTS"
            );
        }

        log.debug("Registration credentials for the user '{}' have been verified", data.email());

        String passwordHash = passwordEncoder.encode(data.password());

        User userData = new User(data.email(), passwordHash, UserRole.USER);

        User savedUser = userRepository.saveUser(userData);

        log.debug("Registration successful for the user '{}'", savedUser.getEmail());

        return new ViewableUser(
            savedUser.getId(),
            savedUser.getEmail(),
            savedUser.getRole(),
            savedUser.getCreatedAt()
        );
    }

    public ResultOfLogin login(@NotNull LoginUser data) {
        Optional<User> userFound = userRepository.findUserByEmail(data.email());

        if(userFound.isEmpty()) {
            throw new UnauthorizedException(
                "The email or password provided is incorrect",
                "INVALID_CREDENTIALS"
            );
        }

        User dbUser = userFound.get();

        log.debug("Login attempt for the user '{}'", dbUser.getEmail());

        boolean matches = passwordEncoder.matches(data.password(), dbUser.getPasswordHash());

        if(!matches) {
            throw new UnauthorizedException(
                "The email or password provided is incorrect",
                "INVALID_CREDENTIALS"
            );
        }

        log.debug("Login credentials verified for the user '{}'", dbUser.getEmail());

        RefreshedTokens tokens = generateNewTokens(dbUser);

        log.debug("Login successful for the user '{}'", dbUser.getEmail());

        return new ResultOfLogin(
            new ViewableUser(
                dbUser.getId(),
                dbUser.getEmail(),
                dbUser.getRole(),
                dbUser.getCreatedAt()
            ),
            tokens.accessToken(),
            tokens.refreshToken()
        );
    }

    public void logout(String refreshToken) {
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

        log.debug("Found refresh token for the user '{}'", storedToken.getUserId());

        if(storedToken.isRevoked()) {
            log.warn("Logout called with already-revoked token for the user '{}'", storedToken.getUserId());
            return;
        }

        boolean revoked = refreshTokenRepository.revokeToken(storedToken.getId());

        if(!revoked) {
            throw new ConflictException(
                "Token revocation failed whilst logging out the user",
                "TOKEN_REVOCATION_ERROR"
            );
        }

        log.info("The user '{}' has logged out", storedToken.getUserId());
    }

    @Transactional
    public RefreshedTokens refreshAccessToken(String rawRefreshToken) {
        if(rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new UnauthorizedException("Refresh token is required", "INVALID_REFRESH_TOKEN");
        }

        UUID userId = jwtService.verifyRefreshToken(rawRefreshToken);

        log.debug("Refresh token verified");

        String refreshTokenHash = tokenService.hashToken(rawRefreshToken);

        Optional<RefreshToken> tokenFound = refreshTokenRepository.findByTokenHash(refreshTokenHash);

        if(tokenFound.isEmpty()) {
            throw new UnauthorizedException(
                "Refresh token with the provided hash could not be found",
                "REFRESH_TOKEN_NOT_FOUND"
            );
        }

        RefreshToken storedToken = tokenFound.get();

        if(!storedToken.getUserId().equals(userId)) {
            throw new UnauthorizedException("Refresh token does not belong to the provided user", "INVALID_REFRESH_TOKEN");
        }

        if(storedToken.isRevoked()) {
            refreshTokenRepository.revokeAllTokensForUser(storedToken.getUserId()); // Runs in its own transaction
            throw new UnauthorizedException("Refresh token was already revoked", "REFRESH_TOKEN_REVOKED");
        }

        if(storedToken.getExpiresAt().isBefore(Instant.now())) {
            throw new UnauthorizedException("Refresh token has expired", "EXPIRED_REFRESH_TOKEN");
        }

        log.debug("Refresh token validated");

        Optional<User> userFound = userRepository.findUserById(storedToken.getUserId());

        if(userFound.isEmpty()) {
            throw new UnauthorizedException("User with the provided token cannot be found", "USER_NOT_FOUND");
        }

        User dbUser = userFound.get();

        try {
            boolean revoked = refreshTokenRepository.revokeToken(storedToken.getId());

            if(!revoked) {
                throw new ConflictException(
                    "Token revocation failed whilst refreshing the access token",
                    "TOKEN_REVOCATION_ERROR"
                );
            }
        } catch (ConflictException e) {
            refreshTokenRepository.revokeAllTokensForUser(storedToken.getUserId()); // Runs in its own transaction
            throw new UnauthorizedException("Refresh token was already revoked", "REFRESH_TOKEN_REVOKED");
        }

        RefreshedTokens refreshedTokens = generateNewTokens(dbUser);

        log.debug("New access and refresh tokens issued");

        return refreshedTokens;
    }

    /**
     * Helper method to create access and refresh tokens as well as persist the refresh token to the database.
     *
     * @param dbUser The user for whom to generate tokens for.
     *
     * @return A RefreshedTokens object containing the new access and refresh tokens.
     */
    private RefreshedTokens generateNewTokens(@NotNull User dbUser) {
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
}
