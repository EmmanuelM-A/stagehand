package com.ema.apigateway.config.settings;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@ConfigurationProperties(prefix = "app.core")
@Validated
public record ApplicationSettings(
    @NotBlank String env
) {
}
