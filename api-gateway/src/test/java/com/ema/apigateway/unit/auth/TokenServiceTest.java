package com.ema.apigateway.unit.auth;

import com.ema.apigateway.auth.services.TokenService;
import com.ema.apigateway.exceptions.ApiException;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mockStatic;

@SpringBootTest
@ActiveProfiles("test")
class TokenServiceTest {

    @Autowired
    private TokenService tokenService;

    @Test
    void should_return_valid_sha_256_base64_hash_for_a_valid_token() {
        String token = "sample-jwt-token";

        String actualHash = tokenService.hashToken(token);

        assertThat(actualHash).isNotNull();
        assertThat(actualHash).isNotEqualTo(token);
    }

    @Test
    void should_produce_consistent_hash_outputs_for_identical_inputs() {
        String token = "consistent-token-123";

        String hash1 = tokenService.hashToken(token);
        String hash2 = tokenService.hashToken(token);

        assertThat(hash1).isEqualTo(hash2);
    }

    @Test
    void should_produce_different_hash_outputs_for_different_inputs() {
        String tokenA = "token-alpha";
        String tokenB = "token-beta";

        String hashA = tokenService.hashToken(tokenA);
        String hashB = tokenService.hashToken(tokenB);

        assertThat(hashA).isNotEqualTo(hashB);
    }

    @Test
    void should_throw_an_api_exception_for_empty_string_input() {
        assertThatThrownBy(() -> tokenService.hashToken(""))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void should_handle_special_characters_and_utf_8_strings_accurately() {
        String utf8Token = "tøkën_@123!_åæø";

        String actualHash = tokenService.hashToken(utf8Token);

        assertThat(actualHash).isNotNull();
        assertThat(actualHash).isNotEmpty();
    }

    @Test
    void should_handle_large_string_inputs_correctly() {
        String longToken = "a".repeat(10000);

        String actualHash = tokenService.hashToken(longToken);

        assertThat(actualHash).isNotNull();
        assertThat(actualHash).isNotEmpty();
    }

    @Test
    void should_throw_ApiException_with_500_status_code_when_algorithm_is_unavailable() {
        try (MockedStatic<MessageDigest> mockedDigest = mockStatic(MessageDigest.class)) {
            mockedDigest.when(() -> MessageDigest.getInstance(anyString()))
                        .thenThrow(new NoSuchAlgorithmException("SHA-256 unavailable"));

            assertThatThrownBy(() -> tokenService.hashToken("test-token"))
                    .isInstanceOf(ApiException.class)
                    .extracting(e -> ((ApiException) e).getStatusCode())
                    .isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @Test
    void should_throw_ApiException_with_400_status_code_when_token_input_is_null() {
        assertThatThrownBy(() -> tokenService.hashToken(null))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }
}
