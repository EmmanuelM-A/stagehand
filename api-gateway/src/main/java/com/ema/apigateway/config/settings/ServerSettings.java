package com.ema.apigateway.config.settings;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.server")
public record ServerSettings(
    String refreshCookieName,
    String authCookiePath
) {}
