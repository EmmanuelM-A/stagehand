package com.ema.apigateway.unit.auth;

import com.ema.apigateway.auth.services.BCryptEncoder;
import com.ema.apigateway.exceptions.UnprocessableEntityException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BCryptEncoderTest {

    private static final String RAW_PASSWORD = "S3cure-Passw0rd!";
    private static final String BCRYPT_FORMAT = "^\\$2[aby]\\$\\d{2}\\$.{53}$";

    private BCryptEncoder bCryptEncoder;

    @BeforeEach
    void setUp() {
        bCryptEncoder = new BCryptEncoder(4);
    }

    @Test
    void should_encode_password_into_bcrypt_hash() {
        String encoded = bCryptEncoder.encode(RAW_PASSWORD);

        assertThat(encoded).isNotNull();
        assertThat(encoded).isNotEqualTo(RAW_PASSWORD);
        assertThat(encoded).matches(BCRYPT_FORMAT);
    }

    @Test
    void should_use_cost_factor_12_when_created_with_default_constructor() {
        BCryptEncoder defaultEncoder = new BCryptEncoder();

        String encoded = defaultEncoder.encode(RAW_PASSWORD);

        assertThat(encoded).startsWith("$2a$12$");
    }

    @Test
    void should_use_configured_cost_factor() {
        String encoded = bCryptEncoder.encode(RAW_PASSWORD);

        assertThat(encoded).startsWith("$2a$04$");
    }

    @Test
    void should_generate_different_hashes_for_same_password() {
        String first = bCryptEncoder.encode(RAW_PASSWORD);
        String second = bCryptEncoder.encode(RAW_PASSWORD);

        assertThat(first).isNotEqualTo(second);
    }

    @Test
    void should_throw_unprocessable_entity_exception_when_encoding_null_password() {
        assertThatThrownBy(() -> bCryptEncoder.encode(null))
                .isInstanceOf(UnprocessableEntityException.class);
    }

    @Test
    void should_match_when_password_is_correct() {
        String encoded = bCryptEncoder.encode(RAW_PASSWORD);

        assertThat(bCryptEncoder.matches(RAW_PASSWORD, encoded)).isTrue();
    }

    @Test
    void should_match_when_both_hashes_of_same_password_are_checked() {
        String first = bCryptEncoder.encode(RAW_PASSWORD);
        String second = bCryptEncoder.encode(RAW_PASSWORD);

        assertThat(bCryptEncoder.matches(RAW_PASSWORD, first)).isTrue();
        assertThat(bCryptEncoder.matches(RAW_PASSWORD, second)).isTrue();
    }

    @Test
    void should_not_match_when_password_is_wrong() {
        String encoded = bCryptEncoder.encode(RAW_PASSWORD);

        assertThat(bCryptEncoder.matches("wrong-password", encoded)).isFalse();
    }

    @Test
    void should_not_match_when_password_differs_by_case() {
        String encoded = bCryptEncoder.encode(RAW_PASSWORD);

        assertThat(bCryptEncoder.matches(RAW_PASSWORD.toUpperCase(), encoded)).isFalse();
    }

    @Test
    void should_not_match_when_password_has_trailing_whitespace() {
        String encoded = bCryptEncoder.encode(RAW_PASSWORD);

        assertThat(bCryptEncoder.matches(RAW_PASSWORD + " ", encoded)).isFalse();
    }

    @Test
    void should_not_match_when_raw_password_is_null() {
        String encoded = bCryptEncoder.encode(RAW_PASSWORD);

        assertThat(bCryptEncoder.matches(null, encoded)).isFalse();
    }

    @Test
    void should_not_match_when_encoded_password_is_null() {
        assertThat(bCryptEncoder.matches(RAW_PASSWORD, null)).isFalse();
    }

    @Test
    void should_not_match_when_encoded_password_is_empty() {
        assertThat(bCryptEncoder.matches(RAW_PASSWORD, "")).isFalse();
    }

    @Test
    void should_not_match_when_encoded_password_is_not_a_bcrypt_hash() {
        assertThat(bCryptEncoder.matches(RAW_PASSWORD, RAW_PASSWORD)).isFalse();
    }

    @Test
    void should_not_match_when_password_is_checked_against_hash_of_another_password() {
        String encoded = bCryptEncoder.encode("another-password");

        assertThat(bCryptEncoder.matches(RAW_PASSWORD, encoded)).isFalse();
    }

    @Test
    void should_throw_unprocessable_entity_exception_when_encoding_empty_password() {
        assertThatThrownBy(() -> bCryptEncoder.encode(""))
                .isInstanceOf(UnprocessableEntityException.class);
    }

    @Test
    void should_encode_and_match_password_with_unicode_characters() {
        String unicodePassword = "pässwörd-密码-🔒";

        String encoded = bCryptEncoder.encode(unicodePassword);

        assertThat(bCryptEncoder.matches(unicodePassword, encoded)).isTrue();
    }

    @Test
    void should_match_hash_created_with_different_cost_factor() {
        String legacyHash = new BCryptPasswordEncoder(10).encode(RAW_PASSWORD);

        assertThat(bCryptEncoder.matches(RAW_PASSWORD, legacyHash)).isTrue();
    }
}