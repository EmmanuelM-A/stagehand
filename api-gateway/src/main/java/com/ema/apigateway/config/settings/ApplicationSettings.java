package com.ema.apigateway.config.settings;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.core")
public record ApplicationSettings(
    String env
) {
}
