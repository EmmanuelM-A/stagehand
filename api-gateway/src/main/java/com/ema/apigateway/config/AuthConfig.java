package com.ema.apigateway.config;

import com.ema.apigateway.auth.services.BCryptEncoder;
import com.ema.apigateway.auth.services.interfaces.PasswordEncoder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AuthConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptEncoder();
    }
}
