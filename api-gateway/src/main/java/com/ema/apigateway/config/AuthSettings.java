package com.ema.apigateway.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.auth")
public record AuthSettings(
    String jwtSecret,
    int accessTokenExpiryMins,
    int refreshTokenExpiryDays
) {
}
