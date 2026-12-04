package com.ema.apigateway.config.settings;

import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@ConfigurationProperties(prefix = "app.repository")
@Validated
public record RepositorySettings(
    @Positive int bulkInsertionBatchSize,
    @Positive int bulkUpdateBatchSize
) {
}
