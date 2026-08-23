package com.ema.apigateway.auth.controllers;

import com.ema.apigateway.auth.domain.CookieConfig;
import com.ema.apigateway.auth.domain.RefreshedTokens;
import com.ema.apigateway.auth.dto.LoginRequest;
import com.ema.apigateway.auth.dto.LoginResponse;
import com.ema.apigateway.auth.dto.RegisterRequest;
import com.ema.apigateway.auth.dto.ViewableUser;
import com.ema.apigateway.auth.services.AuthService;
import com.ema.apigateway.auth.services.CookieService;
import com.ema.apigateway.config.settings.AuthSettings;
import com.ema.apigateway.responses.ApiResponse;
import com.ema.apigateway.responses.SuccessResponse;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final AuthService authService;
    private final CookieService cookieService;
    private final AuthSettings authSettings;

    public AuthController(AuthService authService, CookieService cookieService, AuthSettings authSettings) {
        this.authService = authService;
        this.cookieService = cookieService;
        this.authSettings = authSettings;
    }

    @PostMapping("/register")
    public SuccessResponse<ViewableUser> register(@Valid @RequestBody RegisterRequest request) {
        ViewableUser registeredUser = authService.register(request);

        return ApiResponse.success("User registration successful", registeredUser);
    }

    @PostMapping("/login")
    public SuccessResponse<LoginResponse> login(
        @Valid @RequestBody LoginRequest request,
        HttpServletResponse response
    ) {
        LoginResponse loginResponse = authService.login(request);

        cookieService.setCookie(
            "stagehand_refresh_token",
            loginResponse.refreshToken(),
            response,
            CookieConfig.createHttpOnlySecureConfig(
                "api/v1/auth",
                Duration.ofDays(authSettings.refreshTokenExpiryDays()),
                "Strict"
            )
        );

        // TODO: Check if I should even return the refresh token since I am already setting it in the cookie

        return ApiResponse.success("Login successful", loginResponse);
    }

    @PostMapping("/logout")
    public SuccessResponse<Void> logout(
        @CookieValue(value = "stagehand_refresh_token", required = false)
        String refreshToken,
        HttpServletResponse response
    ) {
        authService.logout(refreshToken);

        cookieService.clearCookie(
            "stagehand_refresh_token",
            response,
            CookieConfig.createHttpOnlySecureConfig(
                "api/v1/auth",
                Duration.ofDays(authSettings.refreshTokenExpiryDays()),
                "Strict"
            )
        );

        return ApiResponse.success("Logout successful");
    }

    @PostMapping("/refresh-token")
    public SuccessResponse<RefreshedTokens> refreshToken(
        @CookieValue("stagehand_refresh_token") String refreshToken,
        HttpServletResponse response
    ) {
        RefreshedTokens refreshedTokens = authService.refreshAccessToken(refreshToken);

        cookieService.setCookie(
            "stagehand_refresh_token",
            refreshedTokens.refreshToken(),
            response,
            CookieConfig.createHttpOnlySecureConfig(
                "api/v1/auth",
                Duration.ofDays(authSettings.refreshTokenExpiryDays()),
                "Strict"
            )
        );

        return ApiResponse.success("Tokens refreshed successfully", refreshedTokens);
    }
}
