package com.ema.apigateway.auth.domain;

import com.ema.apigateway.auth.dto.ViewableUser;

public record ResultOfLogin(
    ViewableUser user,
    String accessToken,
    String refreshToken
) {}
