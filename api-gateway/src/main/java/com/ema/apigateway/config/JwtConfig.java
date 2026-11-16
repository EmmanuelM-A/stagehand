package com.ema.apigateway.config;

import com.ema.apigateway.auth.domain.JwtKeys;
import com.ema.apigateway.config.settings.AuthSettings;
import io.jsonwebtoken.security.Keys;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.nio.charset.StandardCharsets;

@Configuration
public class JwtConfig {

    // Built here so a secret that's too short fails at startup, not inside JwtService's constructor.
    @Bean
    public JwtKeys jwtKeys(AuthSettings authSettings) {
        return new JwtKeys(
            Keys.hmacShaKeyFor(authSettings.accessTokenSecret().getBytes(StandardCharsets.UTF_8)),
            Keys.hmacShaKeyFor(authSettings.refreshTokenSecret().getBytes(StandardCharsets.UTF_8))
        );
    }
}
