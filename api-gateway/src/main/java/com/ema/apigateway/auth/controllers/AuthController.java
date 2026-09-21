package com.ema.apigateway.auth.controllers;

import com.ema.apigateway.auth.domain.CookieConfig;
import com.ema.apigateway.auth.domain.RefreshedTokens;
import com.ema.apigateway.auth.domain.ResultOfLogin;
import com.ema.apigateway.auth.dto.*;
import com.ema.apigateway.auth.services.AuthService;
import com.ema.apigateway.auth.services.CookieService;
import com.ema.apigateway.config.settings.AuthSettings;
import com.ema.apigateway.config.settings.ServerSettings;
import com.ema.apigateway.exceptions.UnauthorizedException;
import com.ema.apigateway.responses.ApiResponse;
import com.ema.apigateway.responses.SuccessResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.util.Optional;

@RestController
@RequestMapping("/api/v1/auth")
@Slf4j
public class AuthController {
    private final AuthService authService;
    private final CookieService cookieService;
    private final AuthSettings authSettings;
    private final ServerSettings serverSettings;

    public AuthController(
        AuthService authService,
        CookieService cookieService,
        AuthSettings authSettings,
        ServerSettings serverSettings
    ) {
        this.authService = authService;
        this.cookieService = cookieService;
        this.authSettings = authSettings;
        this.serverSettings = serverSettings;
    }

    // REFACTOR/FIXME: Use the ResponseEntity for all responses to have consistent status codes and headers

    @PostMapping("/register")
    public ResponseEntity<SuccessResponse<ViewableUser>> register(@Valid @RequestBody RegisterRequest request) {
        ViewableUser registeredUser = authService.register(request);

        SuccessResponse<ViewableUser> response = ApiResponse.success(
            "User registration successful", registeredUser
        );

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/login")
    public SuccessResponse<LoginResponse> login(
        @Valid @RequestBody LoginRequest request,
        HttpServletResponse response
    ) {
        ResultOfLogin result = authService.login(request);

        cookieService.setCookie(
            serverSettings.refreshCookieName(),
            result.refreshToken(),
            response,
            CookieConfig.createHttpOnlySecureConfig(
                authSettings.cookiePath(),
                Duration.ofDays(authSettings.refreshTokenExpiryDays()),
                authSettings.sameSitePolicy()
            )
        );

        return ApiResponse.success(
            "Login successful",
            new LoginResponse(result.user(), result.accessToken())
        );
    }

    @PostMapping("/logout")
    public SuccessResponse<Void> logout(
        HttpServletRequest request,
        HttpServletResponse response
    ) {
        Optional<String> refreshToken = cookieService.readCookie(
            serverSettings.refreshCookieName(),
            request
        );

        if(refreshToken.isEmpty()) {
            log.debug("Logout called with empty refresh token");
            return ApiResponse.success("User is already logged out");
        }

        authService.logout(refreshToken.get());

        cookieService.clearCookie(
            serverSettings.refreshCookieName(),
            response,
            CookieConfig.createHttpOnlySecureConfig(
                authSettings.cookiePath(),
                Duration.ofDays(authSettings.refreshTokenExpiryDays()),
                authSettings.sameSitePolicy()
            )
        );

        return ApiResponse.success("Logout successful");
    }

    @PostMapping("/refresh-token")
    public SuccessResponse<RefreshResponse> refreshToken(
        HttpServletRequest request,
        HttpServletResponse response
    ) {
        Optional<String> refreshToken = cookieService.readCookie(
            serverSettings.refreshCookieName(),
            request
        );

        if(refreshToken.isEmpty()) {
            throw new UnauthorizedException("Refresh token is required", "MISSING_REFRESH_TOKEN");
        }

        RefreshedTokens refreshedTokens = authService.refreshAccessToken(refreshToken.get());

        cookieService.setCookie(
            serverSettings.refreshCookieName(),
            refreshedTokens.refreshToken(),
            response,
            CookieConfig.createHttpOnlySecureConfig(
                authSettings.cookiePath(),
                Duration.ofDays(authSettings.refreshTokenExpiryDays()),
                authSettings.sameSitePolicy()
            )
        );

        return ApiResponse.success(
            "Tokens refreshed successfully",
            new RefreshResponse(refreshedTokens.accessToken())
        );
    }
}
