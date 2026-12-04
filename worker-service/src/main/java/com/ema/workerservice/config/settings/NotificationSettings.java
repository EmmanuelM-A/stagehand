package com.ema.workerservice.config.settings;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.notifications")
public record NotificationSettings(
    String from,
    String gatewayBaseUrl
) {}
