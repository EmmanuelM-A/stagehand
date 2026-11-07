package com.ema.apigateway.support;

import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Compares JSON by content rather than by text. Postgres stores step config as JSONB, which keeps the content but
 * not the original formatting, so a stored config can read back with different spacing.
 */
public final class JsonAssertions {
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private JsonAssertions() {}

    public static void assertSameJson(String actual, String expected) {
        assertThat(JSON.readTree(actual)).isEqualTo(JSON.readTree(expected));
    }
}
