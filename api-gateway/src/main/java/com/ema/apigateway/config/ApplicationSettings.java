package com.ema.apigateway.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.core")
public record ApplicationSettings(
    String env
) {
}
