package com.ema.workerservice.config.settings;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.storage")
public record StorageSettings(
    String endpoint,
    String region,
    String bucket,
    String accessKey,
    String secretKey
) {
}
