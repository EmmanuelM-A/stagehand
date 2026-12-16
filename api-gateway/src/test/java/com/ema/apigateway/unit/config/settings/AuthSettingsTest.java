package com.ema.apigateway.unit.config.settings;

import com.ema.apigateway.config.settings.AuthSettings;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class AuthSettingsTest {

    private Validator validator;

    @BeforeEach
    void setUp() {
        try {
            validator = Validation.buildDefaultValidatorFactory().getValidator();
        } catch (Exception e) {
            throw new RuntimeException("Failed to initialize validator", e);
        }
    }


    @Test
    void should_pass_validation_when_secrets_are_at_least_32_characters() {
        AuthSettings settings = new AuthSettings(
                "/", "stagehand_refresh_token", "Lax",
                "01234567890123456789012345678901",
                "abcdefghijklmnopqrstuvwxyz123456",
                15, 7, 10
        );

        Set<ConstraintViolation<AuthSettings>> violations = validator.validate(settings);

        assertThat(violations).isEmpty();
    }

    @Test
    void should_fail_validation_when_access_token_secret_is_too_short() {
        AuthSettings settings = new AuthSettings(
                "/", "stagehand_refresh_token", "Lax",
                "short_key",
                "abcdefghijklmnopqrstuvwxyz123456",
                15, 7, 10
        );

        Set<ConstraintViolation<AuthSettings>> violations = validator.validate(settings);

        assertThat(violations).hasSize(1);
        assertThat(violations.iterator().next().getPropertyPath().toString()).isEqualTo("accessTokenSecret");
    }

    @Test
    void should_fail_validation_when_refresh_token_secret_is_too_short() {
        AuthSettings settings = new AuthSettings(
                "/", "stagehand_refresh_token", "Lax",
                "01234567890123456789012345678901",
                "short_key",
                15, 7, 10
        );

        Set<ConstraintViolation<AuthSettings>> violations = validator.validate(settings);

        assertThat(violations).hasSize(1);
        assertThat(violations.iterator().next().getPropertyPath().toString()).isEqualTo("refreshTokenSecret");
    }
}
