package com.ema.apigateway.auth.domain;

import java.time.Duration;

public record CookieConfig(
    boolean httpOnly,
    boolean secure,
    String path,
    Duration maxAge,
    String sameSite
) {
    public static CookieConfig createHttpOnlySecureConfig(String path, Duration maxAge, String sameSite) {
        return new CookieConfig(true, true, path, maxAge, sameSite);
    }
}
