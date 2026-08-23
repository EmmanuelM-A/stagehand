package com.ema.apigateway.auth.services;

import com.ema.apigateway.auth.domain.*;
import com.ema.apigateway.auth.dto.LoginRequest;
import com.ema.apigateway.auth.dto.LoginResponse;
import com.ema.apigateway.auth.dto.RegisterRequest;
import com.ema.apigateway.auth.dto.ViewableUser;
import com.ema.apigateway.auth.entities.RefreshToken;
import com.ema.apigateway.auth.entities.User;
import com.ema.apigateway.auth.repositories.RefreshTokenRepository;
import com.ema.apigateway.auth.repositories.UserRepository;
import com.ema.apigateway.auth.services.interfaces.PasswordEncoder;
import com.ema.apigateway.exceptions.BadRequestException;
import com.ema.apigateway.exceptions.UnauthorizedException;
import jakarta.transaction.Transactional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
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

    public ViewableUser register(RegisterRequest request) {
        boolean isEmailTaken = userRepository.findUserByEmail(request.email()).isPresent();

        if(isEmailTaken) {
            throw new BadRequestException(
                "Unable to register with the provided credentials",
                "USER_ALREADY_EXISTS"
            );
        }

        log.debug("Registration credentials for the user '{}' have been verified", request.email());

        String passwordHash = passwordEncoder.encode(request.password());

        User userData = new User(request.email(), passwordHash, UserRole.USER);

        User savedUser = userRepository.saveUser(userData);

        log.debug("Registration successful for the user '{}'", savedUser.getEmail());

        return new ViewableUser(
            savedUser.getId(),
            savedUser.getEmail(),
            savedUser.getRole(),
            savedUser.getCreatedAt()
        );
    }

    public LoginResponse login(LoginRequest request) {
        Optional<User> userFound = userRepository.findUserByEmail(request.email());

        if(userFound.isEmpty()) {
            throw new UnauthorizedException(
                "The email or password provided is incorrect",
                "INVALID_CREDENTIALS"
            );
        }

        User dbUser = userFound.get();

        boolean matches = passwordEncoder.matches(request.password(), dbUser.getPasswordHash());

        if(!matches) {
            throw new UnauthorizedException(
                "The email or password provided is incorrect",
                "INVALID_CREDENTIALS"
            );
        }

        log.debug("Login credentials verified for the user '{}'", dbUser.getEmail());

        String accessToken = jwtService.generateAccessToken(
            new AccessTokenPayload(
                dbUser.getId(),
                dbUser.getRole(),
                dbUser.getEmail()
            )
        );

        GeneratedToken generatedRefreshToken = jwtService.generateRefreshToken(dbUser.getId());

        String hashedRefreshToken = tokenService.hashToken(generatedRefreshToken.token());

        refreshTokenRepository.saveRefreshToken(
            new RefreshToken(
                dbUser.getId(),
                hashedRefreshToken,
                generatedRefreshToken.expiresAt()
            )
        );

        log.debug("Login successful for the user '{}'", dbUser.getEmail());

        return new LoginResponse(
            new ViewableUser(
                dbUser.getId(),
                dbUser.getEmail(),
                dbUser.getRole(),
                dbUser.getCreatedAt()
            ),
            accessToken,
            generatedRefreshToken.token()
        );
    }

    @Transactional
    public void logout(String refreshToken) {
        if(refreshToken.trim().isEmpty()) {
            log.warn("Logout called with empty refresh token");
            return; // TODO: Should this be a return or a thrown exception
        }

        String tokenHash = tokenService.hashToken(refreshToken);

        Optional<RefreshToken> tokenFound = refreshTokenRepository.findByTokenHash(tokenHash);

        if(tokenFound.isEmpty()) {
            log.debug("Logout called with unknown refresh token; treating as already logged out");
            return;
        }

        RefreshToken storedToken = tokenFound.get();

        if(storedToken.isRevoked()) {
            log.debug("Logout called with already-revoked token for the user '{}'", storedToken.getUserId());
            return;
        }

        refreshTokenRepository.revokeToken(storedToken.getId());

        log.info("The user '{}' has logged out", storedToken.getUserId());
    }

    @Transactional
    public RefreshedTokens refreshAccessToken(String rawRefreshToken) {
        // Check if the refresh token provided (via cookies) is a jwt issued cookie
        UUID userId = jwtService.verifyRefreshToken(rawRefreshToken);

        log.debug("Refresh token verified");

        String refreshTokenHash = tokenService.hashToken(rawRefreshToken);

        Optional<RefreshToken> tokenFound = refreshTokenRepository.findByTokenHash(refreshTokenHash);

        if(tokenFound.isEmpty()) {
            throw new UnauthorizedException("Provided refresh token is invalid", "INVALID_REFRESH_TOKEN");
        }

        RefreshToken storedToken = tokenFound.get();

        if(!storedToken.getUserId().equals(userId)) {
            throw new UnauthorizedException("Refresh token does not belong to the provided user", "INVALID_REFRESH_TOKEN");
        }

        if(storedToken.isRevoked()) {
            refreshTokenRepository.revokeAllTokensForUser(storedToken.getUserId());
            throw new UnauthorizedException("Refresh token was already revoked", "REFRESH_TOKEN_REVOKED");
        }

        if(storedToken.getExpiresAt().isBefore(Instant.now())) {
            throw new UnauthorizedException("Refresh token has expired", "EXPIRED_REFRESH_TOKEN");
        }

        log.debug("Refresh token validated");

        Optional<User> dbUser = userRepository.findUserById(storedToken.getUserId());

        if(dbUser.isEmpty()) {
            throw new UnauthorizedException("User with the provided token cannot be found", "USER_NOT_FOUND");
        }

        refreshTokenRepository.revokeToken(storedToken.getId());

        String newAccessToken = jwtService.generateAccessToken(
            new AccessTokenPayload(
                dbUser.get().getId(),
                dbUser.get().getRole(),
                dbUser.get().getEmail()
            )
        );

        GeneratedToken newGeneratedRefreshToken = jwtService.generateRefreshToken(dbUser.get().getId());

        log.debug("New access and refresh tokens issued");

        return new RefreshedTokens(newAccessToken, newGeneratedRefreshToken.token());
    }
}
