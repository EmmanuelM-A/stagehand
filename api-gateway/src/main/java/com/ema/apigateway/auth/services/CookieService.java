package com.ema.apigateway.auth.services;

import com.ema.apigateway.auth.domain.CookieConfig;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.Optional;

@Service
public class CookieService {

    /**
     * Reads a cookie value from the request.
     *
     * @param name The name of the cookie to read.
     * @param request The incoming request.
     *
     * @return The cookie value, or empty when the cookie is absent or blank.
     */
    public Optional<String> readCookie(String name, HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();

        if(cookies == null) {
            return Optional.empty();
        }

        return Arrays.stream(cookies)
            .filter(cookie -> name.equals(cookie.getName()))
            .map(Cookie::getValue)
            .filter(value -> value != null && !value.isBlank())
            .findFirst();
    }

    public void setCookie(String name, String value, HttpServletResponse response, CookieConfig config) {
        ResponseCookie cookie = ResponseCookie.from(name, value)
            .httpOnly(config.httpOnly())
            .secure(config.secure())
            .path(config.path())
            .maxAge(config.maxAge())
            .sameSite(config.sameSite())
            .build();

        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    public void clearCookie(String name, HttpServletResponse response, CookieConfig config) {
        ResponseCookie cookie = ResponseCookie.from(name, "")
            .httpOnly(config.httpOnly())
            .secure(config.secure())
            .path(config.path())
            .maxAge(0) // deletion is always maxAge 0
            .build();

        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }
}