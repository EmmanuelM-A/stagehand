package com.ema.apigateway.unit.auth;

import com.ema.apigateway.auth.domain.CookieConfig;
import com.ema.apigateway.auth.services.CookieService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class CookieServiceTest {

    private static final String COOKIE_NAME = "refresh_token";
    private static final String COOKIE_VALUE = "some-token-value";
    private static final Duration ONE_HOUR = Duration.ofHours(1);
    private static final Duration FIFTEEN_MINUTES = Duration.ofMinutes(15);

    private CookieService cookieService;
    private MockHttpServletRequest request;
    private MockHttpServletResponse response;

    @BeforeEach
    void setUp() {
        cookieService = new CookieService();
        request = new MockHttpServletRequest();
        response = new MockHttpServletResponse();
    }

    private CookieConfig config(boolean httpOnly, boolean secure, String sameSite, Duration maxAge) {
        return new CookieConfig(httpOnly, secure, "/", maxAge, sameSite);
    }

    @Test
    void should_return_cookie_value_when_cookie_is_present() {
        request.setCookies(new Cookie(COOKIE_NAME, COOKIE_VALUE));

        Optional<String> result = cookieService.readCookie(COOKIE_NAME, request);

        assertThat(result).contains(COOKIE_VALUE);
    }

    @Test
    void should_return_empty_when_request_has_no_cookies() {
        Optional<String> result = cookieService.readCookie(COOKIE_NAME, request);

        assertThat(result).isEmpty();
    }

    @Test
    void should_return_empty_when_named_cookie_is_absent() {
        request.setCookies(new Cookie("other_cookie", "other-value"));

        Optional<String> result = cookieService.readCookie(COOKIE_NAME, request);

        assertThat(result).isEmpty();
    }

    @Test
    void should_return_empty_when_cookie_value_is_empty() {
        request.setCookies(new Cookie(COOKIE_NAME, ""));

        Optional<String> result = cookieService.readCookie(COOKIE_NAME, request);

        assertThat(result).isEmpty();
    }

    @Test
    void should_return_empty_when_cookie_value_is_whitespace() {
        request.setCookies(new Cookie(COOKIE_NAME, "   "));

        Optional<String> result = cookieService.readCookie(COOKIE_NAME, request);

        assertThat(result).isEmpty();
    }

    @Test
    void should_return_empty_when_cookie_name_differs_by_case() {
        request.setCookies(new Cookie("REFRESH_TOKEN", COOKIE_VALUE));

        Optional<String> result = cookieService.readCookie(COOKIE_NAME, request);

        assertThat(result).isEmpty();
    }

    @Test
    void should_return_empty_when_requested_name_is_null() {
        request.setCookies(new Cookie(COOKIE_NAME, COOKIE_VALUE));

        Optional<String> result = cookieService.readCookie(null, request);

        assertThat(result).isEmpty();
    }

    @Test
    void should_return_matching_cookie_when_request_has_multiple_cookies() {
        request.setCookies(
            new Cookie("first", "first-value"),
            new Cookie(COOKIE_NAME, COOKIE_VALUE),
            new Cookie("last", "last-value")
        );

        Optional<String> result = cookieService.readCookie(COOKIE_NAME, request);

        assertThat(result).contains(COOKIE_VALUE);
    }

    @Test
    void should_skip_blank_duplicate_and_return_first_non_blank_value() {
        request.setCookies(
            new Cookie(COOKIE_NAME, ""),
            new Cookie(COOKIE_NAME, COOKIE_VALUE)
        );

        Optional<String> result = cookieService.readCookie(COOKIE_NAME, request);

        assertThat(result).contains(COOKIE_VALUE);
    }

    @Test
    void should_add_set_cookie_header_with_name_and_value() {
        cookieService.setCookie(COOKIE_NAME, COOKIE_VALUE, response, config(true, true, "Strict", ONE_HOUR));

        assertThat(response.getHeader(HttpHeaders.SET_COOKIE)).startsWith(COOKIE_NAME + "=" + COOKIE_VALUE);
    }

    @Test
    void should_apply_all_configured_attributes_when_setting_cookie() {
        cookieService.setCookie(COOKIE_NAME, COOKIE_VALUE, response, config(true, true, "Strict", ONE_HOUR));

        assertThat(response.getHeader(HttpHeaders.SET_COOKIE))
            .contains("Path=/")
            .contains("Max-Age=3600")
            .contains("Secure")
            .contains("HttpOnly")
            .contains("SameSite=Strict");
    }

    @Test
    void should_apply_attributes_from_http_only_secure_factory_config() {
        CookieConfig config = CookieConfig.createHttpOnlySecureConfig("/auth", FIFTEEN_MINUTES, "Lax");

        cookieService.setCookie(COOKIE_NAME, COOKIE_VALUE, response, config);

        assertThat(response.getHeader(HttpHeaders.SET_COOKIE))
            .contains("Path=/auth")
            .contains("Max-Age=900")
            .contains("Secure")
            .contains("HttpOnly")
            .contains("SameSite=Lax");
    }

    @Test
    void should_omit_secure_and_http_only_when_disabled_in_config() {
        cookieService.setCookie(COOKIE_NAME, COOKIE_VALUE, response, config(false, false, "Lax", ONE_HOUR));

        assertThat(response.getHeader(HttpHeaders.SET_COOKIE))
            .doesNotContain("Secure")
            .doesNotContain("HttpOnly")
            .contains("SameSite=Lax");
    }

    @Test
    void should_add_one_header_per_cookie_when_setting_multiple_cookies() {
        cookieService.setCookie("access_token", "access-value", response, config(true, true, "Strict", FIFTEEN_MINUTES));
        cookieService.setCookie(COOKIE_NAME, COOKIE_VALUE, response, config(true, true, "Strict", ONE_HOUR));

        List<String> headers = response.getHeaders(HttpHeaders.SET_COOKIE);

        assertThat(headers).hasSize(2);
        assertThat(headers.get(0)).startsWith("access_token=access-value");
        assertThat(headers.get(1)).startsWith(COOKIE_NAME + "=" + COOKIE_VALUE);
    }

    @Test
    void should_add_set_cookie_header_with_empty_value_when_clearing_cookie() {
        cookieService.clearCookie(COOKIE_NAME, response, config(true, true, "Strict", ONE_HOUR));

        assertThat(response.getHeader(HttpHeaders.SET_COOKIE)).startsWith(COOKIE_NAME + "=;");
    }

    @Test
    void should_set_max_age_to_zero_when_clearing_cookie_regardless_of_config() {
        cookieService.clearCookie(COOKIE_NAME, response, config(true, true, "Strict", ONE_HOUR));

        assertThat(response.getHeader(HttpHeaders.SET_COOKIE))
            .contains("Max-Age=0")
            .doesNotContain("Max-Age=3600");
    }

    @Test
    void should_keep_path_and_attributes_from_config_when_clearing_cookie() {
        cookieService.clearCookie(COOKIE_NAME, response, config(true, true, "Strict", ONE_HOUR));

        assertThat(response.getHeader(HttpHeaders.SET_COOKIE))
            .contains("Path=/")
            .contains("Secure")
            .contains("HttpOnly")
            .contains("SameSite=Strict");
    }
}