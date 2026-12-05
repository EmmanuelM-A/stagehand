package com.ema.workerservice.config.settings;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.notifications")
public record NotificationSettings(
    String from,
    String frontendBaseUrl
) {
    public NotificationSettings {
        if (from == null || from.isBlank()) {
            throw new IllegalStateException(
                "Notification 'from' email address is not configured. " +
                    "Please set the 'NOTIFICATIONS_FROM' environment variable."
            );
        }

        if (frontendBaseUrl == null || frontendBaseUrl.isBlank()) {
            throw new IllegalStateException(
                "The frontend base URL for notification links is not configured. " +
                    "Please set the 'FRONTEND_BASE_URL' environment variable."
            );
        }
    }
}
