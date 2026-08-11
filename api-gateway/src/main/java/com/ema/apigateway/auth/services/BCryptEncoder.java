package com.ema.apigateway.auth.services;

import com.ema.apigateway.auth.services.interfaces.PasswordEncoder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

public class BCryptEncoder implements PasswordEncoder {

    private final BCryptPasswordEncoder encoder;

    public BCryptEncoder() {
        this.encoder = new BCryptPasswordEncoder(12);
    }

    @Override
    public String encode(String password) {
        return encoder.encode(password);
    }

    public boolean matches(String rawPassword, String encodedPassword) {
        return encoder.matches(rawPassword, encodedPassword);
    }
}
