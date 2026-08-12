package com.ema.apigateway.auth.services;

import com.ema.apigateway.auth.domain.CookieConfig;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;

import java.time.Duration;

@Service
public class CookieService {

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