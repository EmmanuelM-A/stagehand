package com.ema.apigateway.auth.controllers;

import com.ema.apigateway.auth.domain.AuthenticatedUser;
import com.ema.apigateway.auth.domain.CookieConfig;
import com.ema.apigateway.auth.domain.RefreshedTokens;
import com.ema.apigateway.auth.domain.ResultOfLogin;
import com.ema.apigateway.auth.dto.*;
import com.ema.apigateway.auth.services.AuthService;
import com.ema.apigateway.auth.services.CookieService;
import com.ema.apigateway.config.settings.AuthSettings;
import com.ema.apigateway.exceptions.UnauthorizedException;
import com.ema.apigateway.responses.ApiResponse;
import com.ema.apigateway.responses.SuccessResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.util.Optional;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {
    private final AuthService authService;
    private final CookieService cookieService;
    private final AuthSettings authSettings;

    @PostMapping("/register")
    public ResponseEntity<SuccessResponse<ViewableUser>> register(
        @Valid @RequestBody RegisterUser body
    ) {
        ViewableUser registeredUser = authService.register(body);

        return ApiResponse.success(
            HttpStatus.CREATED,
            "User registration successful",
            registeredUser
        );
    }

    @PostMapping("/login")
    public ResponseEntity<SuccessResponse<LoginResponse>> login(
        @Valid @RequestBody LoginUser body,
        HttpServletResponse response
    ) {
        ResultOfLogin result = authService.login(body);

        cookieService.setCookie(
            authSettings.refreshCookieName(),
            result.refreshToken(),
            response,
            refreshCookieConfig()
        );

        return ApiResponse.success(
            HttpStatus.OK,
            "Login successful",
            new LoginResponse(result.user(), result.accessToken())
        );
    }

    @PostMapping("/logout")
    public ResponseEntity<SuccessResponse<Void>> logout(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        HttpServletRequest request,
        HttpServletResponse response
    ) {
        Optional<String> refreshToken = cookieService.readCookie(
            authSettings.refreshCookieName(),
            request
        );

        if(refreshToken.isEmpty()) {
            throw new UnauthorizedException("Refresh token is required", "MISSING_REFRESH_TOKEN");
        }

        try {
            authService.logout(authenticatedUser.userId(), refreshToken.get());
        } finally {
            cookieService.clearCookie(authSettings.refreshCookieName(), response, refreshCookieConfig());
        }

        return ApiResponse.success(
            HttpStatus.OK,
            "Logout successful"
        );
    }

    @PostMapping("/refresh-token")
    public ResponseEntity<SuccessResponse<RefreshResponse>> refreshToken(
        HttpServletRequest request,
        HttpServletResponse response
    ) {
        Optional<String> refreshToken = cookieService.readCookie(
            authSettings.refreshCookieName(),
            request
        );

        if(refreshToken.isEmpty()) {
            throw new UnauthorizedException("Refresh token is required", "MISSING_REFRESH_TOKEN");
        }

        RefreshedTokens refreshedTokens = authService.refreshAccessToken(refreshToken.get());

        cookieService.setCookie(
            authSettings.refreshCookieName(),
            refreshedTokens.refreshToken(),
            response,
            refreshCookieConfig()
        );

        return ApiResponse.success(
            HttpStatus.OK,
            "Access token refreshed successfully",
            new RefreshResponse(refreshedTokens.accessToken())
        );
    }

    @GetMapping("/me")
    public ResponseEntity<SuccessResponse<ViewableUser>> getMe(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser
    ) {
        ViewableUser currentUser = authService.getCurrentUser(authenticatedUser.userId());

        return ApiResponse.success(
            HttpStatus.OK,
            "Current user retrieved successfully",
            currentUser
        );
    }

    private CookieConfig refreshCookieConfig() {
        return CookieConfig.createHttpOnlySecureConfig(
            authSettings.cookiePath(),
            Duration.ofDays(authSettings.refreshTokenExpiryDays()),
            authSettings.sameSitePolicy()
        );
    }
}
