package com.ema.apigateway.config.settings;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.executions")
public record ExecutionSettings(
    Long streamTimeoutMins
) {}
