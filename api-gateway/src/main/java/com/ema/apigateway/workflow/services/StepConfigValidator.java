package com.ema.apigateway.workflow.services;

import com.ema.apigateway.exceptions.BadRequestException;
import com.ema.shared.execution.StepType;
import com.ema.shared.steps.StepConfig;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Checks a step's config JSON against the config record for its step type.
 * {@code path} prefixes the keys in the error details, e.g. {@code steps[1].config}.
 */
@Component
@RequiredArgsConstructor
public class StepConfigValidator {
    private final ObjectMapper objectMapper;

    private final Validator validator;

    public void validate(StepType stepType, String config, String path) {
        // A missing config parses as "{}", so types with only optional fields get their defaults.
        String json = config == null || config.isBlank() ? "{}" : config;

        StepConfig parsed;

        try {
            parsed = objectMapper.readerFor(stepType.configType())
                .with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .readValue(json);
        } catch (JacksonException e) {
            throw new BadRequestException(
                "Invalid config provided for the step type " + stepType.name(),
                "INVALID_STEP_CONFIG",
                Map.of(path, "Config must be valid JSON matching the " + stepType.name() + " step format"),
                e
            );
        }

        Set<ConstraintViolation<StepConfig>> violations = validator.validate(parsed);

        if (!violations.isEmpty()) {
            Map<String, String> details = new LinkedHashMap<>();

            for (ConstraintViolation<StepConfig> violation : violations) {
                details.put(path + "." + violation.getPropertyPath(), violation.getMessage());
            }

            throw new BadRequestException(
                "Invalid config provided for the step type " + stepType.name(),
                "INVALID_STEP_CONFIG",
                details
            );
        }
    }
}
