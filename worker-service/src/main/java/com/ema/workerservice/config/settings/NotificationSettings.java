package com.ema.workerservice.config.settings;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.notifications")
public record NotificationSettings(
    String from,
    String gatewayBaseUrl
) {
    public NotificationSettings {
        if (from == null || from.isBlank()) {
            throw new IllegalStateException(
                "Notification 'from' email address is not configured. " +
                    "Please set the 'NOTIFICATIONS_FROM' environment variable."
            );
        }
    }
}
