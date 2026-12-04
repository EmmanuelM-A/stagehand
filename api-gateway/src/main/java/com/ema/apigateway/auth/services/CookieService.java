package com.ema.apigateway.auth.services;

import com.ema.apigateway.auth.domain.CookieConfig;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.Arrays;
import java.util.Optional;

@Service
@Validated
public class CookieService {

    /**
     * Reads a cookie value from the request.
     *
     * @param name The name of the cookie to read.
     * @param request The incoming request.
     *
     * @return The cookie value, or empty when the cookie is absent or blank.
     */
    public Optional<String> readCookie(
        @NotBlank String name,
        @NotNull HttpServletRequest request
    ) {
        Cookie[] cookies = request.getCookies();

        if(cookies == null) {
            return Optional.empty();
        }

        return Arrays.stream(cookies)
            .filter(cookie -> cookie.getName().equals(name))
            .map(Cookie::getValue)
            .filter(value -> value != null && !value.isBlank())
            .findFirst();
    }

    /**
     * Adds a Set-Cookie header to the response.
     *
     * @param name The name of the cookie to set.
     * @param value The value of the cookie.
     * @param response The outgoing response.
     * @param config The attributes to apply to the cookie.
     */
    public void setCookie(
        @NotBlank String name,
        @NotBlank String value,
        @NotNull HttpServletResponse response,
        @NotNull CookieConfig config
    ) {
        ResponseCookie cookie = ResponseCookie.from(name, value)
            .httpOnly(config.httpOnly())
            .secure(config.secure())
            .path(config.path())
            .maxAge(config.maxAge())
            .sameSite(config.sameSite())
            .build();

        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    /**
     * Adds a Set-Cookie header that deletes the cookie in the browser.
     *
     * @param name The name of the cookie to clear.
     * @param response The outgoing response.
     * @param config The attributes the cookie was originally set with.
     */
    public void clearCookie(
        @NotBlank String name,
        @NotNull HttpServletResponse response,
        @NotNull CookieConfig config
    ) {
        ResponseCookie cookie = ResponseCookie.from(name, "")
            .httpOnly(config.httpOnly())
            .secure(config.secure())
            .path(config.path())
            .maxAge(0) // deletion is always maxAge 0
            .sameSite(config.sameSite())
            .build();

        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }
}