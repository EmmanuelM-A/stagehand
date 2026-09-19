package com.ema.apigateway.config.settings;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.repository")
public record RepositorySettings(
    int bulkInsertionBatchSize,
    int bulkUpdateBatchSize
) {
}
