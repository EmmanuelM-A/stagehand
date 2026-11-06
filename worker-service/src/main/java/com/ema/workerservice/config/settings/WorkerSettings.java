package com.ema.workerservice.config.settings;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "app.worker")
public record WorkerSettings(
    Duration lockTtl,
    Duration simulatedWorkDuration
) {
}
