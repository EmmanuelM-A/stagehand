package com.ema.apigateway.auth.dto;

public record LoginResponse(
    ViewableUser user,
    String accessToken,
    String refreshToken
) {}
