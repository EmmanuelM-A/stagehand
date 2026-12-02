package com.ema.apigateway.config.settings;

import org.hibernate.validator.constraints.Length;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.auth")
public record AuthSettings(
    String cookiePath,
    String refreshCookieName,
    String sameSitePolicy,
    @Length(min = 32, message = "Access token secret must be at least 32 characters long")
    String accessTokenSecret,
    @Length(min = 32, message = "Refresh token secret must be at least 32 characters long")
    String refreshTokenSecret,
    int accessTokenExpiryMins,
    int refreshTokenExpiryDays
) {
}
