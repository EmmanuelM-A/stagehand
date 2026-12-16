package com.ema.apigateway.config.settings;

import jakarta.validation.constraints.PositiveOrZero;
import org.hibernate.validator.constraints.Length;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@ConfigurationProperties(prefix = "app.auth")
@Validated
public record AuthSettings(
    String cookiePath,
    String refreshCookieName,
    String sameSitePolicy,
    @Length(min = 32, message = "Access token secret must be at least 32 characters long")
    String accessTokenSecret,
    @Length(min = 32, message = "Refresh token secret must be at least 32 characters long")
    String refreshTokenSecret,
    int accessTokenExpiryMins,
    int refreshTokenExpiryDays,
    @PositiveOrZero(message = "Refresh token reuse grace period must not be negative")
    int refreshTokenReuseGraceSecs
) {
}
