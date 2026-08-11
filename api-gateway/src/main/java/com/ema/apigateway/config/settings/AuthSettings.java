package com.ema.apigateway.config.settings;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.auth")
public record AuthSettings(
    String accessTokenSecret,
    String refreshTokenSecret,
    int accessTokenExpiryMins,
    int refreshTokenExpiryDays
) {
}
